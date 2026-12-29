/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.davils.katalog.local

import com.davils.katalog.core.fileSystem
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.files.FileError
import com.davils.katalog.files.write
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.LOCAL
import com.davils.katalog.local.fixture.NOT_FOUND
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.fixture.awaiting
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.hostPath
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.limitFailure
import com.davils.katalog.local.fixture.mounted
import com.davils.katalog.local.fixture.scratch
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import com.davils.katalog.local.internal.disk.ProviderFailures
import com.davils.kollect.core.health.HealthStatus
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val ATTEMPTS: Int = 3
private const val MANY_ATTEMPTS: Int = 50
private const val FILE_EXCEPTION: String = "file_exception"

private val whole: ProviderHint = ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true)

class LocalProviderWatchTest : FunSpec({
    context("a watch") {
        test("reports the changes of the provider itself when the watcher is disabled") {
            written { written ->
                val hints = written.provider.watch().valueOf()

                val hint = hints.awaiting({ hint -> hint is ProviderHint.Touched }) { written.write("b.md").valueOf() }

                hint shouldBe ProviderHint.Touched(RelativePath.parse("b.md"))
            }
        }

        test("reports a file another process creates and moves") {
            written(configure = { watcher = WatcherPreference.Native }) { written ->
                val hints = written.provider.watch().valueOf()
                val created = written.root.file("c.md")
                val staged = written.root.file("e.md")
                val moved = written.root.file("d.md")

                val first = hints.awaiting({ hint -> hint == ProviderHint.Touched(RelativePath.parse("c.md")) }) {
                    created.write(HELLO)
                }
                val second = hints.awaiting({ hint -> hint == ProviderHint.Touched(RelativePath.parse("d.md")) }) {
                    staged.write(HELLO)
                    staged.moveTo(moved) { overwrite() }
                }

                first shouldBe ProviderHint.Touched(RelativePath.parse("c.md"))
                second shouldBe ProviderHint.Touched(RelativePath.parse("d.md"))
            }
        }

        test("asks for a resync of the root for a name the provider cannot show").config(enabledIf = { isPosix }) {
            written(configure = { watcher = WatcherPreference.Native }) { written ->
                val hints = written.provider.watch().valueOf()
                val hostile = written.root.file("bad\u0001name")

                val hint = hints.awaiting({ hint -> hint == whole }) { hostile.write(HELLO) }

                hint shouldBe whole
            }
        }

        test("asks for a resync of the root for a name that is no relative path") {
            written(configure = { watcher = WatcherPreference.Native }) { written ->
                val hints = written.provider.watch().valueOf()
                val unnamed = written.root.file("bad!")

                val hint = hints.awaiting({ hint -> hint == whole }) { unnamed.write(HELLO) }

                hint shouldBe whole
            }
        }

        test("never reports the staging file of its own write") {
            written(configure = { watcher = WatcherPreference.Native }) { written ->
                val hints = written.provider.watch().valueOf()
                val seen = ArrayList<ProviderHint>()
                val after = ProviderHint.Touched(RelativePath.parse("after.md"))

                hints.awaiting({ hint -> seen.add(hint) && hint == after }) {
                    written.write("own.md").valueOf()
                    written.root.file("after.md").write(HELLO)
                }

                val touched = seen.filterIsInstance<ProviderHint.Touched>()
                touched.filter { hint -> hint.path.name?.let(ReservedNames::isStaging) == true } shouldBe emptyList()
            }
        }

        test("past its directories, ends in a watcher a file system restarts, gives up and reports as degraded") {
            val failure = limitFailure()
            val breaking = Platforms.of(changesOf = { flow { throw failure } }, isNativeWatch = { true })

            scratch { root ->
                val files = fileSystem(this) {
                    mount(LOCAL) {
                        local(breaking) {
                            this.root = root.hostPath
                            watcher = WatcherPreference.Native
                        }
                    }
                    watcherBackoff {
                        initial = 10.milliseconds
                        maximum = 50.milliseconds
                        maxConsecutiveFailures = ATTEMPTS
                    }
                }
                try {
                    val state = files.mount(LOCAL)?.watcherState
                    val outcomes = withTimeout(30.seconds) {
                        val restarting = state?.first { candidate -> candidate is WatcherState.Restarting }
                        val failed = state?.first { candidate -> candidate is WatcherState.Failed }
                        listOf(restarting, failed)
                    }

                    failure.error shouldBe FileError.LimitExceeded
                    (outcomes.first() as? WatcherState.Restarting)?.cause shouldBe FILE_EXCEPTION
                    (outcomes.last() as? WatcherState.Failed)?.cause shouldBe FILE_EXCEPTION
                    files.check().status shouldBe HealthStatus.Degraded
                } finally {
                    withContext(NonCancellable) { files.close() }
                }
            }
        }

        test("gives up once its root is gone").config(enabledIf = { isPosix }) {
            mounted(WatcherPreference.Native) { files, root, elsewhere ->
                val state = files.mount(LOCAL)?.watcherState

                root.moveTo(elsewhere)
                val failed = withTimeout(30.seconds) { state?.first { found -> found is WatcherState.Failed } }

                (failed as? WatcherState.Failed)?.cause shouldBe NOT_FOUND
                files.check().status shouldBe HealthStatus.Degraded
            }
        }

        test("watches again once its root is back").config(enabledIf = { isPosix }) {
            mounted(WatcherPreference.Native, attempts = MANY_ATTEMPTS) { files, root, elsewhere ->
                val state = files.mount(LOCAL)?.watcherState

                val moved = root.moveTo(elsewhere)
                val recovered = withTimeout(30.seconds) {
                    state?.first { found -> found is WatcherState.Restarting }
                    moved.moveTo(root)
                    state?.first { found -> found is WatcherState.Watching }
                }

                recovered shouldBe WatcherState.Watching
            }
        }

        test("is unavailable once the provider is closed") {
            written { written ->
                written.provider.close()

                written.provider.watch().failureOf() shouldBe ProviderFailures.closed
            }
        }
    }
})
