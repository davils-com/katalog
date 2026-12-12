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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val VALUE: String = "value"

class FilesResultTest : FunSpec({
    context("a success") {
        test("equals only a success of the same value") {
            FilesResult.Success(VALUE) shouldBe FilesResult.Success(VALUE)
            FilesResult.Success(VALUE).equals(VALUE) shouldBe false
        }

        test("hashes and shows an absent value") {
            val empty = FilesResult.Success(null)

            empty.hashCode() shouldBe 0
            empty.toString() shouldBe "Success()"
            FilesResult.Success(VALUE).toString() shouldBe "Success(String)"
        }
    }

    context("a failure") {
        test("equals only a failure of the same values") {
            val failure = FilesResult.Failure(error = FileError.NotFound, path = null, systemCode = null)

            failure shouldBe FilesResult.Failure(error = FileError.NotFound, path = null, systemCode = null)
            failure shouldNotBe FilesResult.Failure(error = FileError.Failed, path = null, systemCode = null)
            failure.equals(VALUE) shouldBe false
        }

        test("shows its path and its code") {
            val path = FilePath.parse(VALUE)
            val failure = FilesResult.Failure(error = FileError.NotFound, path = path, systemCode = 2)

            failure.toString() shouldContain VALUE
            failure.toString() shouldContain "systemCode=2"
        }
    }
})
