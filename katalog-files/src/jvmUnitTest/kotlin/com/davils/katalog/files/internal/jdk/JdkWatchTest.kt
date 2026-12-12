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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.disk
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.scratch
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private val LIMITS = WatchLimits(capacity = 16, maxDirectories = 16, maxListEntries = 16)

class JdkWatchTest : FunSpec({
    val local = disk()

    context("a closed watch") {
        test("fails to wait for changes") {
            local.scratch { directory ->
                val opened = backend.watch(directory.path, isRecursive = false, limits = LIMITS)
                val polled = opened.then { watch ->
                    watch.close()
                    watch.next(timeoutMillis = 0)
                }

                opened.errorOrNull() shouldBe null
                polled.errorOrNull() shouldBe FileError.Closed
            }
        }
    }
})
