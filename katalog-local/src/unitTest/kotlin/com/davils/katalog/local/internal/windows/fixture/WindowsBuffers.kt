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

package com.davils.katalog.local.internal.windows.fixture

import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val STAT_SIZE: Int = 72
private const val WRITE_TIME: Int = 24
private const val END_OF_FILE: Int = 48
private const val ATTRIBUTES: Int = 56
private const val REPARSE_TAG: Int = 60
private const val ENTRY_HEADER: Int = 68
private const val ENTRY_NAME_LENGTH: Int = 60
private const val ENTRY_ALIGNMENT: Int = 8
private const val SYMLINK_PATHS: Int = 20
private const val MOUNT_POINT_PATHS: Int = 16
private const val EPOCH_TICKS: Long = 116_444_736_000_000_000
private const val TICKS_PER_MILLISECOND: Long = 10_000
private const val SUBSTITUTE_OFFSET: Int = 8
private const val SUBSTITUTE_LENGTH: Int = 10
private const val PRINT_OFFSET: Int = 12
private const val PRINT_LENGTH: Int = 14
private const val FLAGS: Int = 16

internal object WindowsBuffers {
    const val SYMLINK: Int = 0xA000000CL.toInt()
    const val MOUNT_POINT: Int = 0xA0000003L.toInt()

    fun stat(target: ByteBuffer, attributes: Int, tag: Int, size: Long, modifiedMillis: Long) {
        val view = view(target)
        repeat(STAT_SIZE) { index -> view.put(index, 0) }
        view.putLong(WRITE_TIME, modifiedMillis * TICKS_PER_MILLISECOND + EPOCH_TICKS)
        view.putLong(END_OF_FILE, size)
        view.putInt(ATTRIBUTES, attributes)
        view.putInt(REPARSE_TAG, tag)
    }

    fun identity(target: ByteBuffer, volume: Long, id: Long) {
        val view = view(target)
        view.putLong(0, volume)
        view.putLong(Long.SIZE_BYTES, id)
        view.putLong(Long.SIZE_BYTES + Long.SIZE_BYTES, 0)
    }

    fun entries(target: ByteBuffer, names: List<String>): Int = names.foldIndexed(0) { index, position, name ->
        val size = aligned(ENTRY_HEADER + name.length * Char.SIZE_BYTES)
        val view = view(target)
        view.putInt(position, size.takeIf { index < names.lastIndex } ?: 0)
        view.putInt(position + ENTRY_NAME_LENGTH, name.length * Char.SIZE_BYTES)
        name.forEachIndexed { offset, character ->
            view.putChar(
                position + ENTRY_HEADER + offset * Char.SIZE_BYTES,
                character,
            )
        }
        position + size
    }

    fun reparse(target: ByteBuffer, tag: Int, substitute: String, print: String, isRelative: Boolean): Int {
        val view = view(target)
        val start = SYMLINK_PATHS.takeIf { tag == SYMLINK } ?: MOUNT_POINT_PATHS
        view.putInt(0, tag)
        view.putShort(SUBSTITUTE_OFFSET, 0)
        view.putShort(SUBSTITUTE_LENGTH, (substitute.length * Char.SIZE_BYTES).toShort())
        view.putShort(PRINT_OFFSET, (substitute.length * Char.SIZE_BYTES).toShort())
        view.putShort(PRINT_LENGTH, (print.length * Char.SIZE_BYTES).toShort())
        if (tag == SYMLINK) view.putInt(FLAGS, 1.takeIf { isRelative } ?: 0)
        (substitute + print).forEachIndexed { index, character ->
            view.putChar(
                start + index * Char.SIZE_BYTES,
                character,
            )
        }
        return start + (substitute.length + print.length) * Char.SIZE_BYTES
    }

    fun text(buffer: ByteBuffer, characters: Int): String {
        val view = view(buffer)
        return String(CharArray(characters) { index -> view.getChar(index * Char.SIZE_BYTES) })
    }

    fun write(target: ByteBuffer, text: String) {
        val view = view(target)
        text.forEachIndexed { index, character -> view.putChar(index * Char.SIZE_BYTES, character) }
    }

    private fun aligned(size: Int): Int = (size + ENTRY_ALIGNMENT - 1) / ENTRY_ALIGNMENT * ENTRY_ALIGNMENT

    private fun view(buffer: ByteBuffer): ByteBuffer = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
}
