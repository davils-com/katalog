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

import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.FileOperation
import com.davils.katalog.files.FilePath
import kotlinx.io.Buffer
import kotlinx.io.RawSource

private const val END: Long = -1

internal class HandleSource(private val handle: FileHandle, private val path: FilePath) : RawSource {
    private val chunk = ByteArray(DiskLimits.COPY_BUFFER_SIZE)
    private var position: Long = 0

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        val length = minOf(a = byteCount, b = chunk.size.toLong()).toInt()
        val read = handle.read(position = position, target = chunk, offset = 0, length = length)
        val count = read.orThrow(path, FileOperation.Read)
        if (count < 0) return END
        sink.write(source = chunk, startIndex = 0, endIndex = count)
        position += count
        return count.toLong()
    }

    override fun close() {
        handle.close()
    }
}
