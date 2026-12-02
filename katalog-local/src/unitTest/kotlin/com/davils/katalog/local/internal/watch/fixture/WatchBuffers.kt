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

package com.davils.katalog.local.internal.watch.fixture

import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val FS_EVENTS_HEADER: Int = 16
private const val FS_EVENTS_ALIGNMENT: Int = 8
private const val NOTIFY_HEADER: Int = 12
private const val NOTIFY_ALIGNMENT: Int = 4
private const val NOTIFY_NAME_LENGTH: Int = 8

internal object WatchBuffers {
    fun fsEvents(target: ByteBuffer, records: List<Triple<Int, Long, String>>): Int =
        records.fold(0) { position, (flags, eventId, path) ->
            val bytes = path.encodeToByteArray()
            val view = view(target)
            view.putInt(position, flags)
            view.putInt(position + Int.SIZE_BYTES, bytes.size)
            view.putLong(position + Long.SIZE_BYTES, eventId)
            bytes.forEachIndexed { index, byte -> view.put(position + FS_EVENTS_HEADER + index, byte) }
            position + aligned(size = FS_EVENTS_HEADER + bytes.size, alignment = FS_EVENTS_ALIGNMENT)
        }

    fun notifications(target: ByteBuffer, records: List<Pair<Int, String>>): Int =
        records.foldIndexed(0) { index, position, (action, name) ->
            val size = aligned(size = NOTIFY_HEADER + name.length * Char.SIZE_BYTES, alignment = NOTIFY_ALIGNMENT)
            val view = view(target)
            view.putInt(position, size.takeIf { index < records.lastIndex } ?: 0)
            view.putInt(position + Int.SIZE_BYTES, action)
            view.putInt(position + NOTIFY_NAME_LENGTH, name.length * Char.SIZE_BYTES)
            name.forEachIndexed { offset, character ->
                view.putChar(
                    position + NOTIFY_HEADER + offset * Char.SIZE_BYTES,
                    character,
                )
            }
            position + size
        }

    private fun aligned(size: Int, alignment: Int): Int = (size + alignment - 1) / alignment * alignment

    private fun view(buffer: ByteBuffer): ByteBuffer = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
}
