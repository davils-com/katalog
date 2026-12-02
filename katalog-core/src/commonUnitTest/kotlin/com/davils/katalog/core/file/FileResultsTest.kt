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

package com.davils.katalog.core.file

import com.davils.katalog.core.path.Path
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private val PATH: Path = Path.parse("memory://a‮b.md")
private val SUCCESS: FileResult<Int> = FileResult.Success(1)
private val FAILURE: FileResult<Int> = FileResult.Failure(PATH, FileFailure.NotFound)
private const val FALLBACK: Int = 7

class FileResultsTest : FunSpec({
    context("reading a result") {
        test("gives the value of a success") {
            SUCCESS.isSuccess shouldBe true
            SUCCESS.getOrNull() shouldBe 1
            SUCCESS.failureOrNull() shouldBe null
            SUCCESS.getOrThrow() shouldBe 1
            SUCCESS.getOrElse { FALLBACK } shouldBe 1
        }

        test("gives the failure of a failure") {
            FAILURE.isSuccess shouldBe false
            FAILURE.getOrNull() shouldBe null
            FAILURE.failureOrNull()?.failure shouldBe FileFailure.NotFound
            FAILURE.getOrElse { FALLBACK } shouldBe FALLBACK
        }

        test("throws a failure with the path escaped and the cause of a provider") {
            val exception = shouldThrow<FileException> { FAILURE.getOrThrow() }
            exception.message shouldContain "NotFound"
            exception.message shouldNotContain "‮"
            exception.path shouldBe PATH
            val cause = IllegalStateException("x")
            shouldThrow<FileException> {
                FileResult.Failure(PATH, FileFailure.Failed(cause)).getOrThrow()
            }.cause shouldBe cause
        }
    }

    context("transforming a result") {
        test("maps and chains a success") {
            SUCCESS.map { value -> value + 1 }.getOrNull() shouldBe 2
            SUCCESS.flatMap { value -> FileResult.Success(value * 2) }.getOrNull() shouldBe 2
            SUCCESS.fold(onSuccess = { value -> "ok $value" }, onFailure = { "no" }) shouldBe "ok 1"
        }

        test("keeps a failure") {
            FAILURE.map { value -> value + 1 } shouldBe FAILURE
            FAILURE.flatMap { value -> FileResult.Success(value) } shouldBe FAILURE
            FAILURE.fold(
                onSuccess = { "ok" },
                onFailure = { failure -> failure.failure.toString() },
            ) shouldBe "NotFound"
        }

        test("calls back on the matching side only") {
            val seen = mutableListOf<String>()
            SUCCESS.onSuccess { seen += "s" }.onFailure { seen += "f" }
            FAILURE.onSuccess { seen += "s" }.onFailure { seen += "f" }
            seen shouldBe listOf("s", "f")
        }
    }

    context("showing a result") {
        test("shows a success by its type and a failure by its escaped path") {
            SUCCESS.toString() shouldBe "Success(Int)"
            FileResult.Success(null).toString() shouldBe "Success()"
            FAILURE.toString() shouldNotContain "‮"
            SUCCESS shouldBe FileResult.Success(1)
            SUCCESS.hashCode() shouldBe FileResult.Success(1).hashCode()
            FAILURE.hashCode() shouldBe FileResult.Failure(PATH, FileFailure.NotFound).hashCode()
        }
    }
})
