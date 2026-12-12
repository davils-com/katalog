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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val SMALL_LIMIT: Int = 10
private const val LARGE_LIMIT: Int = 200_000
private const val LARGE_SIZE: Int = 100_000
private val BYTES: ByteArray = "content".encodeToByteArray()

class TransfersTest : FunSpec({
    context("writing") {
        test("passes on a write the file refuses") {
            val file = FakeFile(writeOutcome = FileError.NoSpace.failed())

            Transfers.written(to = file, position = 0, source = BYTES, isAppending = false).errorOrNull() shouldBe
                FileError.NoSpace
        }

        test("fails when the file writes nothing") {
            val file = FakeFile(writeOutcome = Raw.Ok(0))

            Transfers.written(to = file, position = 0, source = BYTES, isAppending = true).errorOrNull() shouldBe
                FileError.Failed
        }
    }

    context("reading a whole file") {
        test("grows its buffer past the size the file reported") {
            val content = ByteArray(LARGE_SIZE) { index -> index.toByte() }
            val file = FakeFile(content = content, reportedSize = 0)

            val read = Transfers.readAll(file, limit = LARGE_LIMIT)

            read.valueOrNull()?.contentEquals(content) shouldBe true
        }

        test("refuses more bytes than the limit although the reported size was smaller") {
            val file = FakeFile(content = ByteArray(SMALL_LIMIT * 2), reportedSize = 0)

            Transfers.readAll(file, limit = SMALL_LIMIT).errorOrNull() shouldBe FileError.LimitExceeded
        }

        test("passes on a failed read") {
            val file = FakeFile(content = BYTES, readError = FileError.AccessDenied)

            Transfers.readAll(file, limit = SMALL_LIMIT).errorOrNull() shouldBe FileError.AccessDenied
        }
    }

    context("copying and comparing") {
        test("passes on a failed read of the source") {
            val source = FakeFile(readError = FileError.AccessDenied)

            Transfers.copied(from = source, to = FakeFile()).errorOrNull() shouldBe FileError.AccessDenied
        }

        test("passes on a failed read of the second file") {
            val second = FakeFile(readError = FileError.AccessDenied)

            Transfers.mismatch(FakeFile(content = BYTES), second).errorOrNull() shouldBe FileError.AccessDenied
        }
    }
})
