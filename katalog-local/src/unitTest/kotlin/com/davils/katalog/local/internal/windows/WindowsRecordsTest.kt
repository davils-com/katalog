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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.windows.fixture.WindowsBuffers
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val BUFFER: Int = 512
private const val MODIFIED: Long = 1_700_000_000_123
private const val SIZE: Long = 42
private const val VOLUME: Long = 7
private const val FILE_ID: Long = 255
private const val SECOND_ENTRY: Int = 72
private const val NAME_LENGTH: Int = 60

private fun buffer(): ByteBuffer = ByteBuffer.allocateDirect(BUFFER).order(ByteOrder.LITTLE_ENDIAN)

class WindowsRecordsTest : FunSpec({
    context("a stat record") {
        test("decodes the attributes, the tag, the size and the time") {
            val record = buffer()
            WindowsBuffers.stat(
                target = record,
                attributes = WindowsConstants.ATTRIBUTE_READONLY,
                tag = 0,
                size = SIZE,
                modifiedMillis = MODIFIED,
            )

            val stat = WindowsRecords.stat(record, WindowsRecords.STAT_SIZE)

            stat?.size shouldBe SIZE
            stat?.modifiedMillis shouldBe MODIFIED
            stat?.isReadOnly shouldBe true
            stat?.kind shouldBe NodeKind.File
        }

        test("is refused when it is too short") {
            WindowsRecords.stat(buffer(), WindowsRecords.STAT_SIZE - 1) shouldBe null
            WindowsRecords.stat(ByteBuffer.allocateDirect(1), WindowsRecords.STAT_SIZE) shouldBe null
        }
    }

    context("an identity record") {
        test("decodes the volume and the file id as an unsigned identity") {
            val record = buffer()
            WindowsBuffers.identity(target = record, volume = VOLUME, id = FILE_ID)
            record.putLong(Long.SIZE_BYTES, -1)

            WindowsRecords.identity(
                record,
                WindowsRecords.IDENTITY_SIZE,
            ) shouldBe NodeIdentity("windows:7:0:ffffffffffffffff")
            WindowsRecords.identity(record, WindowsRecords.IDENTITY_SIZE - 1) shouldBe null
            WindowsRecords.identity(ByteBuffer.allocateDirect(1), WindowsRecords.IDENTITY_SIZE) shouldBe null
        }
    }

    context("directory records") {
        test("decode every name of the chain") {
            val records = buffer()
            WindowsBuffers.entries(records, listOf(".", "..", "ä.txt"))

            WindowsRecords.names(records, BUFFER) shouldBe listOf(".", "..", "ä.txt")
        }

        test("are refused when a record leaves the buffer or is misaligned") {
            val records = buffer()
            WindowsBuffers.entries(records, listOf("a", "b"))

            WindowsRecords.names(records, SECOND_ENTRY + 1) shouldBe null
            records.putInt(0, SECOND_ENTRY + 1)
            WindowsRecords.names(records, BUFFER) shouldBe null
            records.putInt(0, 1)
            WindowsRecords.names(records, BUFFER) shouldBe null
            records.putInt(0, 0)
            records.putInt(NAME_LENGTH, -Char.SIZE_BYTES)
            WindowsRecords.names(records, BUFFER) shouldBe null
            records.putInt(NAME_LENGTH, 1)
            WindowsRecords.names(records, BUFFER) shouldBe null
            records.putInt(NAME_LENGTH, BUFFER)
            WindowsRecords.names(records, BUFFER) shouldBe null
            WindowsRecords.names(records, 2) shouldBe null
        }
    }
})
