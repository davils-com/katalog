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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith

private const val VALUE: String = "value"
private const val NOT_FOUND: String = "NotFound"

private fun failure(error: FileError = FileError.NotFound, path: FilePath? = null): FileException =
    FileException(error = error, path = path, operation = FileOperation.Read, systemCode = 2)

class FileResultTest : FunSpec({
    context("the exception") {
        test("names the operation, the error, the escaped path and a remedy") {
            val thrown = failure(path = FilePath.parse("a\u0007b", PathStyle.Posix))

            thrown.error shouldBe FileError.NotFound
            thrown.operation shouldBe FileOperation.Read
            thrown.systemCode shouldBe 2
            thrown.path shouldBe FilePath.parse("a\u0007b", PathStyle.Posix)
            thrown.remedy shouldContain "readTextOrNull()"
            val message = thrown.message.orEmpty()
            message shouldStartWith "Read of "
            message shouldContain NOT_FOUND
            message shouldContain thrown.remedy
            message shouldNotContain "\u0007"
            failure().message.orEmpty() shouldStartWith "Read failed with NotFound."
        }

        test("shows the code of the operating system only for a failure of another kind") {
            val failed = failure(FileError.Failed)
            val failedWithout = FileException(
                error = FileError.Failed,
                path = null,
                operation = FileOperation.Read,
                systemCode = null,
            )

            failed.message.orEmpty() shouldStartWith "Read failed with Failed (system code 2)."
            failedWithout.message.orEmpty() shouldStartWith "Read failed with Failed."
            failure().message.orEmpty() shouldNotContain "system code"
        }

        test("has a remedy for every error during every operation") {
            FileError.entries.forEach { error ->
                FileOperation.entries.forEach { operation ->
                    val thrown = FileException(error = error, path = null, operation = operation, systemCode = null)
                    val remedy = thrown.remedy
                    remedy.isNotBlank() shouldBe true
                    remedy.endsWith(".") shouldBe true
                }
            }
            failure(FileError.Timeout).remedy shouldContain "withLock(timeout = ...)"
            FileException(
                error = FileError.NotFound,
                path = null,
                operation = FileOperation.Write,
                systemCode = null,
            ).remedy shouldContain "createParents()"
        }
    }

    context("a result") {
        test("holds the value of a block that returns") {
            val success = attempt { VALUE }

            success shouldBe attempt { VALUE }
            success.hashCode() shouldBe VALUE.hashCode()
            success.toString() shouldBe "Success(String)"
            attempt { null }.toString() shouldBe "Success()"
            success.equals(VALUE) shouldBe false
            success.getOrNull() shouldBe VALUE
            success.getOrElse { OTHER_CONTENT } shouldBe VALUE
            success.getOrThrow() shouldBe VALUE
            success.exceptionOrNull() shouldBe null
        }

        test("holds the exception of a block that fails and lets others pass") {
            val thrown = failure()
            val result: FileResult<String> = attempt { throw thrown }

            result shouldBe attempt { throw thrown }
            result shouldNotBe attempt { throw failure() }
            result.hashCode() shouldBe thrown.hashCode()
            result.toString() shouldBe "Failure(NotFound, Read)"
            result.equals(VALUE) shouldBe false
            result.getOrNull() shouldBe null
            result.getOrElse { exception -> exception.error.name } shouldBe NOT_FOUND
            result.exceptionOrNull() shouldBe thrown
            shouldThrow<FileException> { result.getOrThrow() } shouldBe thrown
            shouldThrow<IllegalStateException> { attempt { error(VALUE) } }
        }

        test("runs the actions of its outcome only") {
            val seen = ArrayList<String>()
            val succeeded = attempt { VALUE }.onSuccess { value -> seen.add(value) }
            succeeded.onFailure { seen.add("failure") }
            val failed = attempt { throw failure() }.onSuccess { seen.add("success") }
            failed.onFailure { exception -> seen.add(exception.error.name) }

            seen shouldBe listOf(VALUE, NOT_FOUND)
        }
    }
})
