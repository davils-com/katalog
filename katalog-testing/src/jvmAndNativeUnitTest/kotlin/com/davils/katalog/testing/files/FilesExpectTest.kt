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

package com.davils.katalog.testing.files

import com.davils.katalog.files.Disk
import com.davils.katalog.files.FileError
import com.davils.katalog.files.readText
import com.davils.katalog.files.withTempDirectory
import com.davils.katalog.testing.ContractViolation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.coroutines.EmptyCoroutineContext

private const val READING: String = "reading"
private const val MISSING: String = "x"
private const val NOTHING: String = "nothing"

private val disk: Disk = Disk(EmptyCoroutineContext)

class FilesExpectTest : FunSpec({
    context("an expected failure") {
        test("is returned when the disk fails with it") {
            disk.withTempDirectory { directory ->
                val failure = FilesExpect.failure(FileError.NotFound, READING) { directory.file(MISSING).readText() }

                failure.error shouldBe FileError.NotFound
            }
        }

        test("is a violation when the block succeeds or fails otherwise") {
            disk.withTempDirectory { directory ->
                val succeeded = shouldThrow<ContractViolation> {
                    FilesExpect.failure(FileError.NotFound, NOTHING) { }
                }
                val other = shouldThrow<ContractViolation> {
                    FilesExpect.failure(FileError.AlreadyExists, READING) { directory.file(MISSING).readText() }
                }

                succeeded.message shouldContain "succeeded"
                other.message shouldContain "NotFound"
            }
        }
    }

    context("a refusal") {
        test("is a violation when nothing is refused or the refusal gives no reason") {
            FilesExpect.refused("a refusal") { require(false) { "refused" } }

            shouldThrow<ContractViolation> { FilesExpect.refused(NOTHING) { } }
            shouldThrow<ContractViolation> { FilesExpect.refused("a silent refusal") { require(false) { "" } } }
        }
    }

    context("a block for some disks only") {
        test("runs only when its condition holds") {
            val runs = mutableListOf<Boolean>()

            FilesExpect.onlyIf(condition = true) { runs += true }
            FilesExpect.onlyIf(condition = false) { runs += false }

            runs shouldBe listOf(true)
        }
    }
})
