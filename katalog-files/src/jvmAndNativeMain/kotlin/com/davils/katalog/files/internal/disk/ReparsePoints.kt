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

import com.davils.katalog.files.FileError

internal object ReparsePoints {
    const val SYMLINK_TAG: Long = 0xA000000C
    const val MOUNT_POINT_TAG: Long = 0xA0000003

    private const val HEADER_SIZE: Int = 8
    private const val SUBSTITUTE_OFFSET: Int = 8
    private const val SUBSTITUTE_LENGTH: Int = 10
    private const val PRINT_OFFSET: Int = 12
    private const val PRINT_LENGTH: Int = 14
    private const val DATA_LENGTH: Int = 4
    private const val BYTE_MASK: Int = 0xFF
    private const val NT_PREFIX: String = "\\??\\"

    private val bufferStarts: Map<Long, Int> = mapOf(SYMLINK_TAG to 20, MOUNT_POINT_TAG to 16)

    fun target(bytes: ByteArray, length: Int): Raw<String> {
        val isComplete = length in HEADER_SIZE..bytes.size && HEADER_SIZE + unsigned16(bytes, DATA_LENGTH) <= length
        val tag = tagOf(bytes).takeIf { isComplete }
        val start = tag?.let(bufferStarts::get) ?: return refusal(bytes, isComplete)
        val printed = text(
            bytes = bytes,
            length = length,
            offset = start + unsigned16(bytes, PRINT_OFFSET),
            size = unsigned16(bytes, PRINT_LENGTH),
        )
        val substituted = text(
            bytes = bytes,
            length = length,
            offset = start + unsigned16(bytes, SUBSTITUTE_OFFSET),
            size = unsigned16(bytes, SUBSTITUTE_LENGTH),
        )
        val stripped = substituted?.removePrefix(NT_PREFIX)
        val found = printed?.takeIf { it.isNotEmpty() } ?: stripped?.takeIf { it.isNotEmpty() }
        return found?.let { Raw.Ok(it) } ?: FileError.Failed.failed()
    }

    private fun refusal(bytes: ByteArray, isComplete: Boolean): Raw<String> {
        val error = FileError.NotLink.takeIf { isComplete && tagOf(bytes) !in bufferStarts } ?: FileError.Failed
        return error.failed()
    }

    private fun tagOf(bytes: ByteArray): Long =
        unsigned16(bytes, offset = 0).toLong() or (unsigned16(bytes, offset = 2).toLong() shl Short.SIZE_BITS)

    private fun text(bytes: ByteArray, length: Int, offset: Int, size: Int): String? {
        val isInside = size % 2 == 0 && offset >= 0 && offset + size <= length
        if (!isInside) return null
        return CharArray(size / 2) { index -> unsigned16(bytes, offset + index * 2).toChar() }.concatToString()
    }

    private fun unsigned16(bytes: ByteArray, offset: Int): Int {
        val isInside = offset >= 0 && offset + 1 < bytes.size
        if (!isInside) return 0
        val low = bytes[offset].toInt() and BYTE_MASK
        val high = bytes[offset + 1].toInt() and BYTE_MASK
        return low or (high shl Byte.SIZE_BITS)
    }
}
