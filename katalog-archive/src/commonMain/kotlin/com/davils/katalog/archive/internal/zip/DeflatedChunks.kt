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
import com.davils.katalog.archive.internal.inflate.Inflater

internal class DeflatedChunks(
    private val source: ZipSource,
    private var offset: Long,
    private var remaining: Long,
) : EntryChunks {
    private val inflater: Inflater = Inflater()

    override suspend fun next(maxLength: Int): ByteArray? {
        val output = ByteArray(maxLength)
        var written = 0
        while (written == 0 && !inflater.isFinished) {
            if (inflater.isStarved) feed()
            written = inflater.inflate(output = output, offset = 0, length = maxLength)
        }
        if (written == 0 && inflater.input.unconsumed + remaining > 0L) corrupt(Defect.TrailingData)
        return output.copyOf(written).takeIf { written > 0 }
    }

    private suspend fun feed() {
        val length = minOf(a = READ_CHUNK, b = remaining).toInt()
        val bytes = source.bytes(offset = offset, length = length)
        offset += length
        remaining -= length
        inflater.input.append(bytes = bytes, isLast = remaining == 0L)
    }

    private companion object {
        private const val READ_CHUNK: Long = 65_536L
    }
}
