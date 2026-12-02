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
import com.davils.katalog.archive.internal.checkLimit
import com.davils.katalog.archive.internal.corrupt
import com.davils.katalog.archive.internal.unsupported
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.unsafe.UnsafeByteStringApi
import kotlinx.io.bytestring.unsafe.UnsafeByteStringOperations

internal class ZipArchive private constructor(
    val index: ZipIndex,
    private val source: ZipSource,
    private val limits: ReadLimits,
    private val budget: InflationBudget,
) {
    fun stream(entry: ZipEntry): EntryStream {
        val isDeflated = checkReadable(entry)
        val chunks = when (isDeflated) {
            true -> DeflatedChunks(source = source, offset = entry.dataOffset, remaining = entry.compressedSize)
            false -> StoredChunks(source = source, offset = entry.dataOffset, remaining = entry.compressedSize)
        }
        return EntryStream(entry = entry, chunks = chunks, budget = budget)
    }

    suspend fun storedBytes(entry: ZipEntry, offset: Long, length: Int): ByteArray {
        checkReadable(entry)
        budget.charge(length)
        return source.bytes(offset = entry.dataOffset + offset, length = length)
    }

    fun checkReadable(entry: ZipEntry): Boolean {
        entry.unsupported?.let(::unsupported)
        checkLimit(ArchiveLimit.EntrySize, actual = entry.size, allowed = limits.maxEntrySize)
        val isDeflated = entry.method == ZipFormat.DEFLATED
        if (!isDeflated && entry.compressedSize != entry.size) corrupt(Defect.SizeMismatch)
        return isDeflated
    }

    @OptIn(UnsafeByteStringApi::class)
    suspend fun readAll(entry: ZipEntry, limit: ArchiveLimit, allowed: Long): ByteString {
        checkLimit(limit, actual = entry.size, allowed = minOf(a = allowed, b = Int.MAX_VALUE.toLong()))
        val stream = stream(entry)
        val bytes = ByteArray(entry.size.toInt())
        var position = 0
        do {
            val chunk = stream.read()
            chunk?.copyInto(destination = bytes, destinationOffset = position)
            position += chunk?.size ?: 0
        } while (chunk != null)
        return UnsafeByteStringOperations.wrapUnsafe(bytes)
    }

    companion object {
        suspend fun open(reader: RangedSource, size: Long, limits: ReadLimits): ZipArchive {
            val source = ZipSource(size = size, reader = reader)
            return ZipArchive(
                index = ZipReader.index(source, limits),
                source = source,
                limits = limits,
                budget = InflationBudget(limits.maxTotalInflatedSize),
            )
        }
    }
}
