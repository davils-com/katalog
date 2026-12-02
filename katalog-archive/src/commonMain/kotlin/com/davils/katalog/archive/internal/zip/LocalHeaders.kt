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

internal object LocalHeaders {
    private const val VERSION_SIZE: Int = 2
    private const val TIME_SIZE: Int = 4

    suspend fun dataOffsetOf(source: ZipSource, record: CentralRecord, location: CentralLocation): Long {
        if (record.headerOffset > location.declaredStart) corrupt(Defect.EntryOutOfBounds)
        val offset = record.headerOffset + location.prepended
        val headerLength = ZipFormat.LOCAL_SIZE + record.nameLength
        if (headerLength > location.start - offset) corrupt(Defect.EntryOutOfBounds)
        val cursor = ByteCursor(source.bytes(offset = offset, length = headerLength), Defect.LocalHeaderMismatch)
        val signature = cursor.i32()
        cursor.skip(VERSION_SIZE)
        val flags = cursor.u16()
        val method = cursor.u16()
        cursor.skip(TIME_SIZE)
        val crc = cursor.i32()
        val compressedSize = cursor.u32()
        val size = cursor.u32()
        val nameLength = cursor.u16()
        val extraLength = cursor.u16()
        val isSameHeader = signature == ZipFormat.LOCAL_SIGNATURE &&
            flags and ZipFormat.CHECKED_FLAGS == record.flags and ZipFormat.CHECKED_FLAGS
        val isSameEntry = method == record.method && record.nameMatches(cursor.bytes(nameLength))
        if (!isSameHeader || !isSameEntry) corrupt(Defect.LocalHeaderMismatch)
        val dataOffset = offset + headerLength + extraLength
        if (record.compressedSize > location.start - dataOffset) corrupt(Defect.EntryOutOfBounds)
        if (!record.hasDescriptor) {
            val extra = ByteArray(0).takeIf { extraLength == 0 }
                ?: source.bytes(offset = offset + headerLength, length = extraLength)
            val extras = ExtraFields.parse(extra)
            checkSizes(record = record, local = LocalSizes(crc, compressedSize, size), extras = extras)
        }
        return dataOffset
    }

    private fun checkSizes(record: CentralRecord, local: LocalSizes, extras: ExtraFields) {
        val wide = extras.zip64Cursor()
        val size = local.size.takeUnless { it == ZipFormat.MAX_U32 } ?: wide.u64()
        val compressedSize = local.compressedSize.takeUnless { it == ZipFormat.MAX_U32 } ?: wide.u64()
        val isSame = local.crc == record.crc && size == record.size && compressedSize == record.compressedSize
        if (!isSame) corrupt(Defect.LocalHeaderMismatch)
    }

    private data class LocalSizes(val crc: Int, val compressedSize: Long, val size: Long)
}
