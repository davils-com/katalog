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

import com.davils.katalog.archive.internal.ArchiveLimit
import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.archive.internal.UnsupportedFeature
import com.davils.katalog.archive.internal.checkLimit
import com.davils.katalog.archive.internal.corrupt
import com.davils.katalog.archive.internal.unsupported

internal object CentralLocator {
    private const val SIGNATURE_SIZE: Int = 4
    private const val COMMENT_LENGTH_OFFSET: Int = 20

    suspend fun locate(source: ZipSource, limits: ReadLimits): CentralLocation {
        val end = endOf(source)
        val fields = end.takeIf { it.isZip64 }?.let { zip64Of(source, it) } ?: end
        if (fields.isSpanned) unsupported(UnsupportedFeature.SpannedArchive)
        checkLimit(ArchiveLimit.Entries, actual = fields.entries, allowed = limits.maxEntries.toLong())
        checkLimit(
            ArchiveLimit.CentralDirectorySize,
            actual = fields.centralSize,
            allowed = limits.maxCentralDirectorySize,
        )
        val start = fields.centralEnd - fields.centralSize
        val prepended = start - fields.centralOffset
        if (minOf(a = start, b = prepended) < 0L) corrupt(Defect.CentralDirectoryOutOfBounds)
        if (fields.centralSize < fields.entries * ZipFormat.CENTRAL_SIZE) corrupt(Defect.InvalidCentralDirectory)
        return CentralLocation(start = start, size = fields.centralSize, count = fields.entries, prepended = prepended)
    }

    private suspend fun endOf(source: ZipSource): EndFields {
        if (source.size < ZipFormat.END_SIZE) corrupt(Defect.MissingEndRecord)
        val tailLength = minOf(a = source.size, b = (ZipFormat.MAX_COMMENT + ZipFormat.END_SIZE).toLong()).toInt()
        val tailStart = source.size - tailLength
        val tail = source.bytes(offset = tailStart, length = tailLength)
        val position = (tailLength - ZipFormat.END_SIZE downTo 0).firstOrNull { candidate ->
            isEndAt(tail = tail, position = candidate)
        } ?: corrupt(Defect.MissingEndRecord)
        val cursor = ByteCursor(tail, Defect.MissingEndRecord)
        cursor.skip(position + SIGNATURE_SIZE)
        return EndFields(
            disk = cursor.u16().toLong(),
            centralDisk = cursor.u16().toLong(),
            entriesOnDisk = cursor.u16().toLong(),
            entries = cursor.u16().toLong(),
            centralSize = cursor.u32(),
            centralOffset = cursor.u32(),
            centralEnd = tailStart + position,
        )
    }

    private fun isEndAt(tail: ByteArray, position: Int): Boolean {
        val cursor = ByteCursor(tail, Defect.MissingEndRecord)
        cursor.skip(position)
        val signature = cursor.i32()
        cursor.skip(COMMENT_LENGTH_OFFSET - SIGNATURE_SIZE)
        val commentLength = cursor.u16()
        return signature == ZipFormat.END_SIGNATURE && commentLength == cursor.remaining
    }

    private suspend fun zip64Of(source: ZipSource, end: EndFields): EndFields? {
        val locatorPosition = end.centralEnd - ZipFormat.ZIP64_LOCATOR_SIZE
        val locator = locatorPosition.takeIf { it >= 0L }?.let { position ->
            ByteCursor(source.bytes(offset = position, length = ZipFormat.ZIP64_LOCATOR_SIZE), Defect.InvalidZip64)
        }
        return locator?.takeIf { it.i32() == ZipFormat.ZIP64_LOCATOR_SIGNATURE }?.let { cursor ->
            val recordDisk = cursor.u32()
            val declared = cursor.u64()
            val disks = cursor.u32()
            if (recordDisk != 0L || disks > 1L) unsupported(UnsupportedFeature.SpannedArchive)
            recordOf(
                source = source,
                position = recordPosition(source, locatorPosition, declared),
                end = locatorPosition,
            )
        }
    }

    private suspend fun recordPosition(source: ZipSource, locatorPosition: Long, declared: Long): Long {
        val latest = locatorPosition - ZipFormat.ZIP64_END_SIZE
        val candidates = listOf(latest, declared).filter { candidate -> candidate in 0L..latest }
        return candidates.firstOrNull { candidate ->
            val signature = ByteCursor(source.bytes(offset = candidate, length = SIGNATURE_SIZE), Defect.InvalidZip64)
            signature.i32() == ZipFormat.ZIP64_END_SIGNATURE
        } ?: corrupt(Defect.InvalidZip64)
    }

    private suspend fun recordOf(source: ZipSource, position: Long, end: Long): EndFields {
        val cursor = ByteCursor(source.bytes(offset = position, length = ZipFormat.ZIP64_END_SIZE), Defect.InvalidZip64)
        cursor.skip(SIGNATURE_SIZE)
        val recordSize = cursor.u64()
        cursor.skip(SIGNATURE_SIZE)
        val fields = EndFields(
            disk = cursor.u32(),
            centralDisk = cursor.u32(),
            entriesOnDisk = cursor.u64(),
            entries = cursor.u64(),
            centralSize = cursor.u64(),
            centralOffset = cursor.u64(),
            centralEnd = position,
        )
        val smallest = minOf(a = fields.entriesOnDisk, b = fields.entries, c = fields.centralSize)
        val isValid = recordSize == end - position - ZipFormat.ZIP64_END_LEADING &&
            minOf(a = smallest, b = fields.centralOffset) >= 0L
        if (!isValid) corrupt(Defect.InvalidZip64)
        return fields
    }
}
