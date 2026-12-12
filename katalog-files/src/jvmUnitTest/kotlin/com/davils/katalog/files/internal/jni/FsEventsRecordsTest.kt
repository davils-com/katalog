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

package com.davils.katalog.files.internal.jni

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer

private const val CREATED: Int = 0x100
private const val PATH_LENGTH: Int = 4
private const val EVENT_ID: Int = 8
private const val TOO_LONG: Int = 1_000
private const val CUT: Int = 3
private const val UNALIGNED: Int = 17
private const val ALIGNED: Int = 24
private const val FIRST: String = "/w/a"
private const val SECOND: String = "/w/grün/b.txt"

private fun fsEvents(vararg records: Pair<Int, String>): Pair<ByteBuffer, Int> {
    val sizes = records.map { [_, path] ->
        FsEventsRecords.aligned(FsEventsRecords.HEADER + path.encodeToByteArray().size)
    }
    val buffer = DirectBytes.allocated(sizes.sum().coerceAtLeast(1))
    var position = 0
    records.forEachIndexed { index, [flags, path] ->
        val bytes = path.encodeToByteArray()
        buffer.putInt(position, flags)
        buffer.putInt(position + PATH_LENGTH, bytes.size)
        buffer.putLong(position + EVENT_ID, index.toLong())
        buffer.put(position + FsEventsRecords.HEADER, bytes)
        position += sizes[index]
    }
    return buffer to position
}

class FsEventsRecordsTest : FunSpec({
    context("decoding the records of the event stream") {
        test("reads every aligned record") {
            val [buffer, length] = fsEvents(CREATED to FIRST, CREATED to SECOND)

            FsEventsRecords.read(buffer, length) shouldContainExactly listOf(
                FsEventsRecord(flags = CREATED, path = FIRST),
                FsEventsRecord(flags = CREATED, path = SECOND),
            )
        }

        test("refuses a record that runs past the end") {
            val [buffer, length] = fsEvents(CREATED to FIRST)
            buffer.putInt(PATH_LENGTH, TOO_LONG)

            FsEventsRecords.read(buffer, length) shouldBe null
            FsEventsRecords.read(buffer, CUT) shouldBe null
        }

        test("reads nothing from an empty batch") {
            FsEventsRecords.read(DirectBytes.allocated(1), 0) shouldBe emptyList()
            FsEventsRecords.aligned(UNALIGNED) shouldBe ALIGNED
        }
    }
})
