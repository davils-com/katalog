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

import com.davils.katalog.local.internal.host.NodeIdentity
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TICKS_PER_MILLISECOND: Long = 10_000
private const val EPOCH_DIFFERENCE_MILLIS: Long = 11_644_473_600_000
private const val WRITE_TIME: Int = 24
private const val END_OF_FILE: Int = 48
private const val ATTRIBUTES: Int = 56
private const val REPARSE_TAG: Int = 60
private const val ENTRY_NAME_LENGTH: Int = 60
private const val ENTRY_NAME: Int = 68
private const val VOLUME: Int = 0
private const val FILE_ID: Int = 8
private const val FILE_ID_LOW: Int = 16
private const val HEX: Int = 16
private const val ALIGNMENT: Int = 8

internal object WindowsRecords {
    const val STAT_SIZE: Int = 72
    const val IDENTITY_SIZE: Int = 24

    fun stat(buffer: ByteBuffer, length: Int): WindowsStat? {
        if (length < STAT_SIZE || buffer.capacity() < STAT_SIZE) return null
        val view = littleEndian(buffer)
        return WindowsStat(
            attributes = view.getInt(ATTRIBUTES),
            reparseTag = view.getInt(REPARSE_TAG),
            size = view.getLong(END_OF_FILE),
            modifiedMillis = view.getLong(WRITE_TIME) / TICKS_PER_MILLISECOND - EPOCH_DIFFERENCE_MILLIS,
        )
    }

    fun identity(buffer: ByteBuffer, length: Int): NodeIdentity? {
        if (length < IDENTITY_SIZE || buffer.capacity() < IDENTITY_SIZE) return null
        val view = littleEndian(buffer)
        val volume = hexOf(view.getLong(VOLUME))
        val high = hexOf(view.getLong(FILE_ID_LOW))
        val low = hexOf(view.getLong(FILE_ID))
        return NodeIdentity("windows:$volume:$high:$low")
    }

    fun names(buffer: ByteBuffer, length: Int): List<String>? {
        val bounded = minOf(a = length, b = buffer.capacity())
        return namesFrom(view = littleEndian(buffer), length = bounded, position = 0, found = emptyList())
    }

    private tailrec fun namesFrom(view: ByteBuffer, length: Int, position: Int, found: List<String>): List<String>? {
        val entry = entryAt(view, length, position)
        if (entry == null || entry.isLast) return entry?.let { last -> found + last.name }
        return namesFrom(view = view, length = length, position = position + entry.next, found = found + entry.name)
    }

    private fun entryAt(view: ByteBuffer, length: Int, position: Int): Entry? {
        val isHeaderInside = position.toLong() + ENTRY_NAME <= length
        if (!isHeaderInside) return null
        return entryOf(view, length, position)
    }

    private fun entryOf(view: ByteBuffer, length: Int, position: Int): Entry? {
        val next = view.getInt(position)
        val nameBytes = view.getInt(position + ENTRY_NAME_LENGTH)
        val end = position.toLong() + ENTRY_NAME + nameBytes
        val isAligned = next >= ENTRY_NAME && next % ALIGNMENT == 0
        val isNextValid = next == 0 || isAligned
        val isNameValid = nameBytes >= 0 && nameBytes % Char.SIZE_BYTES == 0 && end <= length
        if (!isNextValid || !isNameValid) return null
        val name = WideText.decode(
            view = view,
            offset = position + ENTRY_NAME,
            characters = nameBytes / Char.SIZE_BYTES,
        )
        return Entry(next = next, name = name)
    }

    private fun hexOf(value: Long): String = value.toULong().toString(HEX)

    private fun littleEndian(buffer: ByteBuffer): ByteBuffer = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)

    private data class Entry(val next: Int, val name: String) {
        val isLast: Boolean get() = next == 0
    }
}
