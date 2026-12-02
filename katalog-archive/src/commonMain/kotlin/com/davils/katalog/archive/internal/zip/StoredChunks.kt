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

internal class StoredChunks(
    private val source: ZipSource,
    private var offset: Long,
    private var remaining: Long,
) : EntryChunks {
    override suspend fun next(maxLength: Int): ByteArray? {
        if (remaining == 0L) return null
        val length = minOf(a = maxLength.toLong(), b = remaining, c = READ_CHUNK).toInt()
        val chunk = source.bytes(offset = offset, length = length)
        offset += length
        remaining -= length
        return chunk
    }

    private companion object {
        private const val READ_CHUNK: Long = 65_536L
    }
}
