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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainInOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val POLL_MILLIS: Long = 20
private const val ROUNDS: Int = 2_000
private const val DIRECTORY_NAME: String = "short-lived"
private const val NESTED_NAME: String = "nested"
private const val LAST_NAME: String = "last.txt"
private const val SUPERUSER: String = "root"
private const val ROOT_NAME: String = "root"
private val PATIENCE = 30.seconds
private val LIMITS = WatchLimits(capacity = 100_000, maxDirectories = 1_000, maxListEntries = 1_000)
private val isLinux: Boolean = Host.current.system == HostSystem.Linux

private fun Disk.watching(directory: DiskDirectory, limits: WatchLimits = LIMITS): WatchHandle {
    val opened = backend.watch(directory.path, isRecursive = true, limits = limits)
    return when (opened) {
        is Raw.Ok -> opened.value
        is Raw.Failed -> throw AssertionError("expected a watch but was ${opened.error}")
    }
}

private suspend fun WatchHandle.observedUntil(last: DiskFile): Raw<List<WatchEvent>> {
    val events = ArrayList<WatchEvent>()
    val started = TimeSource.Monotonic.markNow()
    var outcome: Raw<List<WatchEvent>> = Raw.Ok(events)
    var isSeen = false
    while (outcome is Raw.Ok && !isSeen && started.elapsedNow() < PATIENCE) {
        last.write(CONTENT) { fast() }
        outcome = next(POLL_MILLIS)
        events.addAll(outcome.valueOrNull().orEmpty())
        isSeen = events.any { event -> event.path == last.path }
    }
    return outcome.map { events }
}

private fun WatchHandle.failureDuring(job: Job): FileError? {
    var error: FileError? = null
    while (error == null && job.isActive) error = next(POLL_MILLIS).errorOrNull()
    return error
}

private fun CoroutineScope.churning(
    directory: DiskDirectory,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): Job = launch(dispatcher) {
    repeat(ROUNDS) {
        val outer = directory.created(DIRECTORY_NAME)
        val inner = outer.created(NESTED_NAME)
        inner.delete()
        outer.delete()
    }
}

class VanishedDirectoryTest : FunSpec({
    onEveryBackend { disk ->
        context("a directory that vanishes below a recursive watch") {
            test("does not end the watch when it is gone before its creation is read") {
                disk.scratch { directory ->
                    val watch = watching(directory)
                    directory.created(DIRECTORY_NAME).delete()
                    val last = directory.file(LAST_NAME)

                    val observed = watch.observedUntil(last)
                    val events = observed.valueOrNull().orEmpty()

                    watch.close()
                    observed.errorOrNull() shouldBe null
                    events.any { event -> event.path == last.path } shouldBe true
                }
            }

            test("is still reported as created and deleted").config(enabledIf = { isLinux }) {
                disk.scratch { directory ->
                    val watch = watching(directory)
                    val vanished = directory.created(DIRECTORY_NAME)
                    vanished.delete()

                    val observed = watch.observedUntil(directory.file(LAST_NAME))
                    val events = observed.valueOrNull().orEmpty()

                    watch.close()
                    observed.errorOrNull() shouldBe null
                    events shouldContainInOrder
                        listOf(WatchEvent.Created(vanished.path), WatchEvent.Deleted(vanished.path))
                }
            }

            test("does not end the watch when a file has taken its place") {
                disk.scratch { directory ->
                    val watch = watching(directory)
                    directory.created(DIRECTORY_NAME).delete()
                    directory.written(DIRECTORY_NAME)

                    val observed = watch.observedUntil(directory.file(LAST_NAME))

                    watch.close()
                    observed.errorOrNull() shouldBe null
                }
            }

            test("does not end the watch while directories come and go") {
                disk.scratch { directory ->
                    val watch = watching(directory)

                    val error = coroutineScope { watch.failureDuring(churning(directory)) }
                    val observed = watch.observedUntil(directory.file(LAST_NAME))

                    watch.close()
                    error shouldBe null
                    observed.errorOrNull() shouldBe null
                }
            }

            test("is watched when it is created again").config(enabledIf = { isLinux }) {
                disk.scratch { directory ->
                    val watch = watching(directory)
                    directory.created(DIRECTORY_NAME).delete()
                    val first = watch.observedUntil(directory.file(LAST_NAME))
                    val again = directory.created(DIRECTORY_NAME)

                    val observed = watch.observedUntil(again.file(LAST_NAME))
                    val events = observed.valueOrNull().orEmpty()

                    watch.close()
                    first.errorOrNull() shouldBe null
                    observed.errorOrNull() shouldBe null
                    events.any { event -> event.path == again.path.resolve(LAST_NAME) } shouldBe true
                }
            }
        }

        context("a failure of a recursive watch") {
            test("is reported beyond its directories").config(enabledIf = { isLinux }) {
                disk.scratch { directory ->
                    val watch = watching(directory, LIMITS.copy(maxDirectories = 1))
                    directory.created(DIRECTORY_NAME)

                    val observed = watch.observedUntil(directory.file(LAST_NAME))

                    watch.close()
                    observed.errorOrNull() shouldBe FileError.LimitExceeded
                }
            }

            test("is reported for a directory that stays denied").config(enabledIf = { isLinux }) {
                disk.scratch { directory ->
                    val watch = watching(directory)
                    val denied = directory.created(DIRECTORY_NAME)
                    val restored = disk().directory(denied.path)
                    val isRestricted = denied.info().owner != SUPERUSER
                    denied.setPermissions(permissions("-wx------"))

                    val observed = watch.observedUntil(directory.file(LAST_NAME))

                    restored.setPermissions(permissions("rwx------"))
                    watch.close()
                    observed.errorOrNull() shouldBe FileError.AccessDenied.takeIf { isRestricted }
                }
            }

            val isInotify = isLinux && disk.capabilities.backend != FilesBackend.Jdk
            test("is reported once the watched directory is gone too").config(enabledIf = { isInotify }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)
                    val watch = watching(root)
                    root.created(DIRECTORY_NAME).delete()
                    root.delete()

                    val read = watch.next(POLL_MILLIS)
                    val polled = watch.next(POLL_MILLIS)

                    watch.close()
                    read.errorOrNull() shouldBe null
                    polled.errorOrNull() shouldBe FileError.NotFound
                }
            }
        }
    }
})
