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

package com.davils.katalog.local.internal.windows

import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val HEADER: Int = 8
private const val SYMLINK_PATHS: Int = 20
private const val MOUNT_POINT_PATHS: Int = 16
private const val SUBSTITUTE_OFFSET: Int = 8
private const val SUBSTITUTE_LENGTH: Int = 10
private const val PRINT_OFFSET: Int = 12
private const val PRINT_LENGTH: Int = 14
private const val FLAGS: Int = 16
private const val DATA_LENGTH: Int = 4
private const val UNSIGNED_SHORT: Int = 0xFFFF
private const val NT_PREFIX: String = """\??\"""

internal object ReparseRecords {
    const val MAX_SIZE: Int = 16 * 1_024

    private val pathStarts: Map<Int, Int> = mapOf(
        WindowsConstants.TAG_SYMLINK to SYMLINK_PATHS,
        WindowsConstants.TAG_MOUNT_POINT to MOUNT_POINT_PATHS,
    )

    fun encode(target: String, isRelative: Boolean): ByteBuffer? {
        val absolute = NT_PREFIX + target
        val substitute = target.takeIf { isRelative } ?: absolute
        val pathBytes = (substitute.length + target.length) * Char.SIZE_BYTES
        val total = SYMLINK_PATHS + pathBytes
        if (total > MAX_SIZE) return null
        val buffer = ByteBuffer.allocateDirect(total).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0, WindowsConstants.TAG_SYMLINK)
        buffer.putShort(DATA_LENGTH, (total - HEADER).toShort())
        buffer.putShort(SUBSTITUTE_OFFSET, 0)
        buffer.putShort(SUBSTITUTE_LENGTH, (substitute.length * Char.SIZE_BYTES).toShort())
        buffer.putShort(PRINT_OFFSET, (substitute.length * Char.SIZE_BYTES).toShort())
        buffer.putShort(PRINT_LENGTH, (target.length * Char.SIZE_BYTES).toShort())
        buffer.putInt(FLAGS, WindowsConstants.SYMLINK_FLAG_RELATIVE.takeIf { isRelative } ?: 0)
        (substitute + target).forEachIndexed { index, character ->
            buffer.putChar(SYMLINK_PATHS + index * Char.SIZE_BYTES, character)
        }
        return buffer
    }

    fun decode(buffer: ByteBuffer, length: Int): String? {
        val bounded = minOf(a = length, b = buffer.capacity())
        if (bounded < SYMLINK_PATHS) return null
        val view = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        return pathStarts[view.getInt(0)]?.let { start -> targetOf(view, bounded, start) }
    }

    private fun targetOf(view: ByteBuffer, length: Int, start: Int): String? {
        val print = textAt(
            view = view,
            length = length,
            start = start,
            offsetField = PRINT_OFFSET,
            lengthField = PRINT_LENGTH,
        )
        val substitute = textAt(
            view = view,
            length = length,
            start = start,
            offsetField = SUBSTITUTE_OFFSET,
            lengthField = SUBSTITUTE_LENGTH,
        )
        return print?.takeIf { text -> text.isNotEmpty() } ?: substitute?.takeIf { text -> text.isNotEmpty() }
    }

    private fun textAt(view: ByteBuffer, length: Int, start: Int, offsetField: Int, lengthField: Int): String? {
        val offset = view.getShort(offsetField).toInt() and UNSIGNED_SHORT
        val bytes = view.getShort(lengthField).toInt() and UNSIGNED_SHORT
        val isInside = bytes % Char.SIZE_BYTES == 0 && start + offset + bytes <= length
        if (!isInside) return null
        return WideText.decode(view = view, offset = start + offset, characters = bytes / Char.SIZE_BYTES)
    }
}
