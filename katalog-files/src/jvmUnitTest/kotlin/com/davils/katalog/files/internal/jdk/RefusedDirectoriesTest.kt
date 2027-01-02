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
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.failed
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class RefusedDirectoriesTest : FunSpec({
    val denied = FileError.AccessDenied.failed()
    val failed = FileError.Failed.failed()

    context("entering a directory that is refused") {
        test("reports it as missing once it is gone, whether it was denied or failed") {
            listOf(denied, failed).forEach { refused ->
                val entered = RefusedDirectories.entered(isPresent = { false }) { refused }

                entered.errorOrNull() shouldBe FileError.NotFound
            }
        }

        test("enters the directory that took its place") {
            val outcomes = ArrayDeque<Raw<Unit>>(listOf(denied, failed, done))

            val entered = RefusedDirectories.entered(isPresent = { true }) { outcomes.removeFirst() }

            entered.errorOrNull() shouldBe null
            outcomes.size shouldBe 0
        }

        test("reports a refusal that lasts after a bounded number of retries") {
            listOf(denied, failed).forEach { refused ->
                val calls = ArrayList<Unit>()

                val entered = RefusedDirectories.entered(isPresent = { true }) {
                    calls.add(Unit)
                    refused
                }

                entered.errorOrNull() shouldBe refused.error
                calls.size shouldBe RefusedDirectories.MAX_RETRIES + 1
            }
        }

        test("asks for nothing after a success or another failure") {
            val limited = FileError.LimitExceeded.failed()
            val unasked = { throw AssertionError("asked although nothing was refused") }

            RefusedDirectories.entered(unasked) { done }.errorOrNull() shouldBe null
            RefusedDirectories.entered(unasked) { limited }.errorOrNull() shouldBe FileError.LimitExceeded
        }
    }
})
