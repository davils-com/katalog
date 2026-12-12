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

package com.davils.katalog.files.internal.windows

private const val CREATION_TIME: Int = 8
private const val LAST_ACCESS_TIME: Int = 16
private const val LAST_WRITE_TIME: Int = 24
private const val END_OF_FILE: Int = 48
private const val FILE_ATTRIBUTES: Int = 56
private const val REPARSE_TAG: Int = 60
private const val NUMBER_OF_LINKS: Int = 64
private const val VOLUME: Int = 0
private const val FILE_ID_LOW: Int = 8
private const val FILE_ID_HIGH: Int = 16
private const val ENTRY_NAME_LENGTH: Int = 60
private const val ENTRY_NAME: Int = 68
private const val ENTRY_ALIGNMENT: Int = 8
private const val HEX: Int = 16
private const val HEX_DIGITS: Int = 16
private const val BYTE_MASK: Long = 0xFF

internal object NtRecords {
    fun stat(bytes: ByteArray): NtStat = NtStat(
        creation = int64(bytes, CREATION_TIME),
        lastAccess = int64(bytes, LAST_ACCESS_TIME),
        lastWrite = int64(bytes, LAST_WRITE_TIME),
        size = int64(bytes, END_OF_FILE),
        attributes = int32(bytes, FILE_ATTRIBUTES),
        reparseTag = int32(bytes, REPARSE_TAG),
        linkCount = int32(bytes, NUMBER_OF_LINKS),
    )

    fun identity(bytes: ByteArray): String {
        val volume = int64(bytes, VOLUME).toULong()
        val volumeText = volume.toString(HEX)
        val high = padded(int64(bytes, FILE_ID_HIGH))
        val low = padded(int64(bytes, FILE_ID_LOW))
        return "$volumeText:$high$low"
    }

    fun names(bytes: ByteArray, length: Long): List<String>? {
        val bound = length.coerceIn(minimumValue = 0, maximumValue = bytes.size.toLong()).toInt()
        val names = ArrayList<String>()
        var position = 0
        var next = -1
        while (next != 0) {
            val entry = entryAt(bytes = bytes, bound = bound, position = position) ?: return null
            names.add(entry.name)
            next = entry.next
            position += next
        }
        return names
    }

    fun text(bytes: ByteArray, characters: Long): String? {
        val isFitting = characters in 1 until bytes.size / Char.SIZE_BYTES
        if (!isFitting) return null
        return utf16(bytes = bytes, offset = 0, characters = characters.toInt())
    }

    fun int32(bytes: ByteArray, offset: Int): Int {
        val value = littleEndian(bytes = bytes, offset = offset, width = Int.SIZE_BYTES)
        return value.toInt()
    }

    fun int64(bytes: ByteArray, offset: Int): Long = littleEndian(
        bytes = bytes,
        offset = offset,
        width = Long.SIZE_BYTES,
    )

    private fun entryAt(bytes: ByteArray, bound: Int, position: Int): Entry? {
        val isHeaderInside = position.toLong() + ENTRY_NAME <= bound
        val next = int32(bytes, position)
        val nameBytes = int32(bytes, position + ENTRY_NAME_LENGTH)
        val isAligned = next >= ENTRY_NAME && next % ENTRY_ALIGNMENT == 0 && position.toLong() + next < bound
        val isNameInside = nameBytes >= 0 &&
            nameBytes % Char.SIZE_BYTES == 0 &&
            position.toLong() + ENTRY_NAME + nameBytes <= bound
        val isValid = isHeaderInside && (next == 0 || isAligned) && isNameInside
        if (!isValid) return null
        val name = utf16(bytes = bytes, offset = position + ENTRY_NAME, characters = nameBytes / Char.SIZE_BYTES)
        return Entry(next = next, name = name)
    }

    private fun utf16(bytes: ByteArray, offset: Int, characters: Int): String {
        val decoded = CharArray(characters.coerceAtLeast(0)) { index ->
            val unit = littleEndian(bytes = bytes, offset = offset + index * Char.SIZE_BYTES, width = Char.SIZE_BYTES)
            unit.toInt().toChar()
        }
        return decoded.concatToString()
    }

    private fun littleEndian(bytes: ByteArray, offset: Int, width: Int): Long {
        val isInside = offset >= 0 && offset.toLong() + width <= bytes.size
        if (!isInside) return 0
        return (0 until width).fold(initial = 0L) { value, index ->
            val byte = bytes[offset + index].toLong() and BYTE_MASK
            val shift = index * Byte.SIZE_BITS
            value or (byte shl shift)
        }
    }

    private fun padded(value: Long): String {
        val text = value.toULong().toString(HEX)
        return text.padStart(length = HEX_DIGITS, padChar = '0')
    }

    private class Entry(val next: Int, val name: String)
}
