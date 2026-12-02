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

package com.davils.katalog.local.internal.watch

import com.davils.katalog.local.internal.windows.WideText
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object DirectoryChangeRecords {
    const val HEADER: Int = 12
    const val ALIGNMENT: Int = 4
    private const val ACTION: Int = 4
    private const val NAME_LENGTH: Int = 8

    fun read(buffer: ByteBuffer, length: Int): List<Pair<Int, String>>? {
        val bounded = minOf(a = length, b = buffer.capacity())
        val view = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        return recordsFrom(view = view, length = bounded, position = 0, found = emptyList())
    }

    private tailrec fun recordsFrom(
        view: ByteBuffer,
        length: Int,
        position: Int,
        found: List<Pair<Int, String>>,
    ): List<Pair<Int, String>>? {
        val record = recordAt(view, length, position)
        if (record == null || record.isLast) return record?.let { last -> found + last.change }
        return recordsFrom(
            view = view,
            length = length,
            position = position + record.next,
            found = found + record.change,
        )
    }

    private fun recordAt(view: ByteBuffer, length: Int, position: Int): ChangeRecord? {
        if (position.toLong() + HEADER > length) return null
        return recordWithin(view, length, position)
    }

    private fun recordWithin(view: ByteBuffer, length: Int, position: Int): ChangeRecord? {
        val next = view.getInt(position)
        val nameBytes = view.getInt(position + NAME_LENGTH)
        val isAligned = next >= HEADER && next % ALIGNMENT == 0
        val isNextValid = next == 0 || isAligned
        val end = position.toLong() + HEADER + nameBytes
        val isNameValid = nameBytes >= 0 && nameBytes % Char.SIZE_BYTES == 0 && end <= length
        if (!isNextValid || !isNameValid) return null
        val name = WideText.decode(view = view, offset = position + HEADER, characters = nameBytes / Char.SIZE_BYTES)
        return ChangeRecord(next = next, change = view.getInt(position + ACTION) to name)
    }

    private data class ChangeRecord(val next: Int, val change: Pair<Int, String>) {
        val isLast: Boolean get() = next == 0
    }
}
