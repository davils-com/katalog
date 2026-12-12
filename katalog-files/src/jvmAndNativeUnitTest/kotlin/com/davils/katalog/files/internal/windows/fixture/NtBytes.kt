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

package com.davils.katalog.files.internal.windows.fixture

import com.davils.katalog.files.internal.windows.NtConstants

private const val FILE_ID: Int = 0
private const val CREATION_TIME: Int = 8
private const val LAST_ACCESS_TIME: Int = 16
private const val LAST_WRITE_TIME: Int = 24
private const val END_OF_FILE: Int = 48
private const val FILE_ATTRIBUTES: Int = 56
private const val REPARSE_TAG: Int = 60
private const val NUMBER_OF_LINKS: Int = 64
private const val ENTRY_NAME_LENGTH: Int = 60
private const val ENTRY_NAME: Int = 68
private const val ENTRY_ALIGNMENT: Int = 8
private const val SUBSTITUTE_OFFSET: Int = 8
private const val SUBSTITUTE_LENGTH: Int = 10
private const val PRINT_OFFSET: Int = 12
private const val PRINT_LENGTH: Int = 14
private const val FLAGS: Int = 16
private const val SYMLINK_PATHS: Int = 20
private const val MOUNT_POINT_PATHS: Int = 16
private const val HEADER: Int = 8
private const val DATA_LENGTH: Int = 4
private const val BYTE_MASK: Long = 0xFF

internal object NtBytes {
    fun stat(target: ByteArray, node: NtNode) {
        val content = (node as? NtNode.File)?.content
        val size = content?.size ?: 0
        val tag = (node as? NtNode.Link)?.tag ?: 0
        target.fill(0)
        putLong(target, FILE_ID, node.id)
        putLong(target, CREATION_TIME, node.creation)
        putLong(target, LAST_ACCESS_TIME, node.lastAccess)
        putLong(target, LAST_WRITE_TIME, node.lastWrite)
        putLong(target, END_OF_FILE, size.toLong())
        putInt(target = target, offset = FILE_ATTRIBUTES, value = node.attributes or kindOf(node))
        putInt(target = target, offset = REPARSE_TAG, value = tag)
        putInt(target = target, offset = NUMBER_OF_LINKS, value = node.links)
    }

    fun identity(target: ByteArray, volume: Long, id: Long) {
        target.fill(0)
        putLong(target, 0, volume)
        putLong(target, Long.SIZE_BYTES, id)
    }

    fun entries(target: ByteArray, names: List<String>): Int = names.foldIndexed(0) { index, position, name ->
        val size = sizeOf(name)
        val next = size.takeIf { index < names.lastIndex } ?: 0
        putInt(target = target, offset = position, value = next)
        putInt(target = target, offset = position + ENTRY_NAME_LENGTH, value = name.length * Char.SIZE_BYTES)
        text(target, position + ENTRY_NAME, name)
        position + size
    }

    fun kindOf(node: NtNode): Int = when (node) {
        is NtNode.Directory -> NtConstants.ATTRIBUTE_DIRECTORY
        is NtNode.File -> 0
        is NtNode.Device -> NtConstants.ATTRIBUTE_DEVICE
        is NtNode.Link -> NtConstants.ATTRIBUTE_REPARSE_POINT or directoryBit(node.isDirectory)
    }

    fun sizeOf(name: String): Int {
        val raw = ENTRY_NAME + name.length * Char.SIZE_BYTES
        return (raw + ENTRY_ALIGNMENT - 1) / ENTRY_ALIGNMENT * ENTRY_ALIGNMENT
    }

    fun reparse(target: ByteArray, tag: Int, substitute: String, print: String): Int {
        val start = SYMLINK_PATHS.takeIf { tag == NtConstants.TAG_SYMLINK } ?: MOUNT_POINT_PATHS
        val substituteBytes = substitute.length * Char.SIZE_BYTES
        val total = start + substituteBytes + print.length * Char.SIZE_BYTES
        putInt(target = target, offset = 0, value = tag)
        putShort(target = target, offset = DATA_LENGTH, value = total - HEADER)
        putShort(target = target, offset = SUBSTITUTE_OFFSET, value = 0)
        putShort(target = target, offset = SUBSTITUTE_LENGTH, value = substituteBytes)
        putShort(target = target, offset = PRINT_OFFSET, value = substituteBytes)
        putShort(target = target, offset = PRINT_LENGTH, value = print.length * Char.SIZE_BYTES)
        if (tag == NtConstants.TAG_SYMLINK) putInt(target = target, offset = FLAGS, value = 0)
        text(target, start, substitute + print)
        return total
    }

    fun text(target: ByteArray, offset: Int, text: String) {
        text.forEachIndexed { index, character ->
            putShort(target = target, offset = offset + index * Char.SIZE_BYTES, value = character.code)
        }
    }

    fun putInt(target: ByteArray, offset: Int, value: Int) {
        put(target = target, offset = offset, value = value.toLong(), width = Int.SIZE_BYTES)
    }

    fun putLong(target: ByteArray, offset: Int, value: Long) {
        put(target = target, offset = offset, value = value, width = Long.SIZE_BYTES)
    }

    fun getInt(source: ByteArray, offset: Int): Int = (0 until Int.SIZE_BYTES).fold(0) { value, index ->
        val byte = source[offset + index].toInt() and BYTE_MASK.toInt()
        val shift = index * Byte.SIZE_BITS
        value or (byte shl shift)
    }

    private fun directoryBit(isDirectory: Boolean): Int = NtConstants.ATTRIBUTE_DIRECTORY.takeIf { isDirectory } ?: 0

    private fun putShort(target: ByteArray, offset: Int, value: Int) {
        put(target = target, offset = offset, value = value.toLong(), width = Short.SIZE_BYTES)
    }

    private fun put(target: ByteArray, offset: Int, value: Long, width: Int) {
        repeat(width) { index ->
            val shift = index * Byte.SIZE_BITS
            target[offset + index] = (value shr shift and BYTE_MASK).toByte()
        }
    }
}
