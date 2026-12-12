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
import kotlinx.io.RawSink
import kotlinx.io.readTo

internal class HandleSink(private val handle: FileHandle, private val path: FilePath) : RawSink {
    private val chunk = ByteArray(DiskLimits.COPY_BUFFER_SIZE)
    private var position: Long = 0

    override fun write(source: Buffer, byteCount: Long) {
        var remaining = byteCount
        while (remaining > 0) {
            val length = minOf(a = remaining, b = chunk.size.toLong()).toInt()
            source.readTo(sink = chunk, startIndex = 0, endIndex = length)
            val part = chunk.copyOf(length)
            val written = Transfers.written(to = handle, position = position, source = part, isAppending = false)
            written.orThrow(path, FileOperation.Write)
            position += length
            remaining -= length
        }
    }

    override fun flush() = Unit

    override fun close() = Unit
}
