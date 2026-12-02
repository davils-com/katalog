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

package com.davils.katalog.archive.internal.zip

import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.corrupt

internal object CentralDirectory {
    private const val VERSIONS_SIZE: Int = 4
    private const val ATTRIBUTES_SIZE: Int = 6

    fun parse(bytes: ByteArray, count: Long): List<CentralRecord> {
        val cursor = ByteCursor(bytes, Defect.InvalidCentralDirectory)
        val records = ArrayList<CentralRecord>()
        while (cursor.remaining > 0 && records.size < count) records += record(cursor, records.size)
        if (cursor.remaining > 0 || records.size.toLong() != count) corrupt(Defect.InvalidCentralDirectory)
        return records
    }

    private fun record(cursor: ByteCursor, position: Int): CentralRecord {
        if (cursor.i32() != ZipFormat.CENTRAL_SIGNATURE) corrupt(Defect.InvalidCentralDirectory)
        cursor.skip(VERSIONS_SIZE)
        val flags = cursor.u16()
        val method = cursor.u16()
        val time = cursor.u16()
        val date = cursor.u16()
        val crc = cursor.i32()
        val compressedSize = cursor.u32()
        val size = cursor.u32()
        val nameLength = cursor.u16()
        val extraLength = cursor.u16()
        val commentLength = cursor.u16()
        val disk = cursor.u16()
        cursor.skip(ATTRIBUTES_SIZE)
        val headerOffset = cursor.u32()
        val name = cursor.bytes(nameLength)
        val extras = ExtraFields.parse(cursor.bytes(extraLength))
        cursor.skip(commentLength)
        val wide = extras.zip64Cursor()
        val realSize = size.takeUnless { it == ZipFormat.MAX_U32 } ?: wide.u64()
        val realCompressedSize = compressedSize.takeUnless { it == ZipFormat.MAX_U32 } ?: wide.u64()
        val realOffset = headerOffset.takeUnless { it == ZipFormat.MAX_U32 } ?: wide.u64()
        val realDisk = disk.toLong().takeUnless { it == ZipFormat.MAX_U16.toLong() } ?: wide.u32()
        if (minOf(a = realSize, b = realCompressedSize, c = realOffset) < 0L) corrupt(Defect.InvalidZip64)
        if (realDisk != 0L) corrupt(Defect.InvalidCentralDirectory)
        return CentralRecord(
            position = position,
            flags = flags,
            method = method,
            modifiedEpochSeconds = extras.modifiedEpochSeconds ?: dosEpochSeconds(time = time, date = date),
            crc = crc,
            compressedSize = realCompressedSize,
            size = realSize,
            headerOffset = realOffset,
            name = name,
        )
    }
}
