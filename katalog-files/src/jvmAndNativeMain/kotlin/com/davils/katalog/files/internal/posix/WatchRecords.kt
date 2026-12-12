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

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.WatchEvent

internal object WatchRecords {
    private const val BYTE_MASK: Int = 0xFF

    fun created(directory: String, name: String): WatchEvent? = pathOf(directory, name)?.let { WatchEvent.Created(it) }

    fun deleted(directory: String, name: String): WatchEvent? = pathOf(directory, name)?.let { WatchEvent.Deleted(it) }

    fun modified(directory: String, name: String): WatchEvent? = pathOf(
        directory,
        name,
    )?.let { WatchEvent.Modified(it) }

    fun overflow(directory: String): WatchEvent? =
        FilePath.parseOrNull(directory, PathStyle.Posix)?.let { WatchEvent.Overflow(it) }

    fun childOf(directory: String, name: String): String = directory.trimEnd('/') + "/" + name

    fun littleEndian(bytes: ByteArray, offset: Int): Int = (0 until Int.SIZE_BYTES).fold(initial = 0) { value, index ->
        val byte = bytes[offset + index].toInt() and BYTE_MASK
        val shift = index * Byte.SIZE_BITS
        value or (byte shl shift)
    }

    private fun pathOf(directory: String, name: String): FilePath? = FilePath.parseOrNull(
        childOf(directory, name),
        PathStyle.Posix,
    )
}
