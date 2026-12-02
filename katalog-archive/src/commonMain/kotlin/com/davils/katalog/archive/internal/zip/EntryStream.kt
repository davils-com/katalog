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
import com.davils.katalog.archive.internal.inflate.Crc32
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.unsafe.UnsafeByteStringApi
import kotlinx.io.bytestring.unsafe.UnsafeByteStringOperations

internal class EntryStream(
    private val entry: ZipEntry,
    private val chunks: EntryChunks,
    private val budget: InflationBudget,
) {
    private val crc: Crc32 = Crc32()
    private var produced: Long = 0L
    private var isDone: Boolean = false

    @OptIn(UnsafeByteStringApi::class)
    suspend fun read(): ByteString? {
        val chunk = chunkOrNull()
        if (chunk == null) {
            finish()
            return null
        }
        produced += chunk.size
        if (produced > entry.size) corrupt(Defect.SizeMismatch)
        budget.charge(chunk.size)
        crc.update(bytes = chunk, offset = 0, length = chunk.size)
        return UnsafeByteStringOperations.wrapUnsafe(chunk)
    }

    private suspend fun chunkOrNull(): ByteArray? = when (isDone) {
        true -> null
        false -> chunks.next(minOf(a = entry.size - produced + 1L, b = CHUNK_SIZE).toInt())
    }

    private fun finish() {
        val isChecked = !isDone
        isDone = true
        if (isChecked && produced != entry.size) corrupt(Defect.SizeMismatch)
        if (isChecked && crc.value != entry.crc) corrupt(Defect.ChecksumMismatch)
    }

    private companion object {
        private const val CHUNK_SIZE: Long = 65_536L
    }
}
