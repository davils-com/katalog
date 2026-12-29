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

import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.files.write
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.LOCAL
import com.davils.katalog.local.fixture.NOT_FOUND
import com.davils.katalog.local.fixture.awaiting
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.mounted
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

class LocalWatchJvmTest : FunSpec({
    context("the watcher of the JDK") {
        test("reports a file another process creates") {
            written(configure = { watcher = WatcherPreference.Jdk }) { written ->
                val hints = written.provider.watch().valueOf()
                val created = RelativePath.parse("c.md")

                val hint = hints.awaiting({ hint -> hint == ProviderHint.Touched(created) }) {
                    written.root.file("c.md").write(HELLO)
                }

                hint shouldBe ProviderHint.Touched(created)
            }
        }

        test("ends in a mount that gives up once its root is gone").config(enabledIf = { isPosix }) {
            mounted(WatcherPreference.Jdk) { files, root, elsewhere ->
                val state = files.mount(LOCAL)?.watcherState

                root.moveTo(elsewhere)
                val failed = withTimeout(30.seconds) { state?.first { found -> found is WatcherState.Failed } }

                (failed as? WatcherState.Failed)?.cause shouldBe NOT_FOUND
            }
        }
    }
})
