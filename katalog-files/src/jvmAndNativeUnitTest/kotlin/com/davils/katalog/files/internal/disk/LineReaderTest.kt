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

private const val LIMIT: Int = 8
private const val WIDE_LIMIT: Int = 200_000
private const val LONG_LINE: Int = 150_000

private fun readerOf(text: String, limit: Int = LIMIT): LineReader =
    LineReader(handle = FakeFile(content = text.encodeToByteArray()), limit = limit, start = 0)

private fun LineReader.all(isFinal: Boolean): List<Any?> {
    val found = ArrayList<Any?>()
    var next = next(isFinal)
    while (next is Raw.Ok && next.value != null) {
        found.add(next.value)
        next = next(isFinal)
    }
    found.add(next.errorOrNull())
    return found
}

class LineReaderTest : FunSpec({
    context("splitting lines") {
        test("splits at every kind of line break and keeps a last line without one only when final") {
            readerOf("a\r\nb\rc\nd").all(isFinal = true) shouldBe listOf("a", "b", "c", "d", null)
            readerOf("a\r\nb\rc\nd").all(isFinal = false) shouldBe listOf("a", "b", "c", null)
            readerOf("").all(isFinal = true) shouldBe listOf(null)
        }

        test("waits for the line feed after a carriage return at the end of what it read") {
            readerOf("a\r").all(isFinal = false) shouldBe listOf("a", null)
            readerOf("a\r").all(isFinal = true) shouldBe listOf("a", null)
        }

        test("grows its buffer for a line longer than one chunk") {
            val long = "x".repeat(LONG_LINE)
            val reader = readerOf("$long\nb\n", limit = WIDE_LIMIT)

            reader.all(isFinal = true) shouldBe listOf(long, "b", null)
        }

        test("starts again where it is told") {
            val reader = readerOf("ab\ncd\n")
            reader.next(isFinal = true)
            reader.restarted(start = 0)

            reader.all(isFinal = true) shouldBe listOf("ab", "cd", null)
            reader.position shouldBe "ab\ncd\n".length.toLong()
        }
    }

    context("failing") {
        test("refuses a line beyond its limit, ended or not") {
            readerOf("123456789\n").all(isFinal = true) shouldBe listOf(FileError.LimitExceeded)
            readerOf("123456789").all(isFinal = true) shouldBe listOf(FileError.LimitExceeded)
            readerOf("1234567890123").all(isFinal = false) shouldBe listOf(FileError.LimitExceeded)
        }

        test("passes on a failure to read and text that is no UTF-8") {
            val failing = LineReader(handle = FakeFile(readError = FileError.AccessDenied), limit = LIMIT, start = 0)
            val malformed = byteArrayOf(0xC3.toByte(), 0x28, 0x0A)
            val broken = LineReader(handle = FakeFile(content = malformed), limit = LIMIT, start = 0)

            failing.all(isFinal = true) shouldBe listOf(FileError.AccessDenied)
            broken.all(isFinal = true) shouldBe listOf(FileError.MalformedText)
        }
    }
})
