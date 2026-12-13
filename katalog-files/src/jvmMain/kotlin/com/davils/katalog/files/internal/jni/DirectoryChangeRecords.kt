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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.WatchEvent
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val HEADER: Int = 12
private const val ALIGNMENT: Int = 4
private const val ACTION: Int = 4
private const val NAME_LENGTH: Int = 8
private const val SEPARATOR: Char = '\\'
private const val CURRENT: String = "."
private const val PARENT: String = ".."

internal class DirectoryChangeRecords(private val root: FilePath, private val isRecursive: Boolean) {
    private val kinds: Map<Int, (FilePath) -> WatchEvent> = mapOf(
        ADDED to { path -> WatchEvent.Created(path) },
        REMOVED to { path -> WatchEvent.Deleted(path) },
        MODIFIED to { path -> WatchEvent.Modified(path) },
        RENAMED_OLD to { path -> WatchEvent.Deleted(path) },
        RENAMED_NEW to { path -> WatchEvent.Created(path) },
    )

    fun decode(buffer: ByteBuffer, length: Int): List<WatchEvent> {
        val overflow = listOf(WatchEvent.Overflow(root))
        val decoded = changesOf(buffer, length)?.map { [action, name] -> action to eventOf(action, name) }
        val events = decoded?.let(::paired) ?: overflow
        return overflow.takeIf { events.any { event -> event is WatchEvent.Overflow } } ?: events
    }

    private fun paired(decoded: List<Pair<Int, WatchEvent?>>): List<WatchEvent> {
        val events = ArrayList<WatchEvent>()
        val missing: Pair<Int, WatchEvent?> = NONE to null
        var index = 0
        while (index < decoded.size) {
            val [action, event] = decoded[index]
            val [nextAction, next] = decoded.getOrNull(index + 1) ?: missing
            val isMove = action == RENAMED_OLD && nextAction == RENAMED_NEW && event != null && next != null
            when (isMove) {
                true -> events.add(WatchEvent.Moved(from = event.path, path = next.path))
                false -> event?.let(events::add)
            }
            index += 2.takeIf { isMove } ?: 1
        }
        return events
    }

    private fun changesOf(buffer: ByteBuffer, length: Int): List<Pair<Int, String>>? {
        val bounded = minOf(a = length, b = buffer.capacity())
        val view = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val changes = ArrayList<Pair<Int, String>>()
        var position = 0
        var isLast = bounded == 0
        var isBroken = false
        while (!isLast && !isBroken) {
            val record = recordAt(view, bounded, position)
            isBroken = record == null
            record?.let { [next, change] ->
                changes.add(change)
                position += next
                isLast = next == 0
            }
        }
        return changes.takeUnless { isBroken }
    }

    private fun recordAt(view: ByteBuffer, length: Int, position: Int): Pair<Int, Pair<Int, String>>? {
        if (position.toLong() + HEADER > length) return null
        return recordWithin(view, length, position)
    }

    private fun recordWithin(view: ByteBuffer, length: Int, position: Int): Pair<Int, Pair<Int, String>>? {
        val next = view.getInt(position)
        val nameBytes = view.getInt(position + NAME_LENGTH)
        val isAligned = next >= HEADER && next % ALIGNMENT == 0
        val isNextValid = next == 0 || isAligned
        val end = position.toLong() + HEADER + nameBytes
        val isNameValid = nameBytes >= 0 && nameBytes % Char.SIZE_BYTES == 0 && end <= length
        val characters = (nameBytes / Char.SIZE_BYTES).takeIf { isNextValid && isNameValid } ?: return null
        val name = String(CharArray(characters) { index -> view.getChar(position + HEADER + index * Char.SIZE_BYTES) })
        return next to (view.getInt(position + ACTION) to name)
    }

    private fun eventOf(action: Int, name: String): WatchEvent? {
        val names = name.split(SEPARATOR).filter(String::isNotEmpty)
        val isUsable = names.isNotEmpty() && names.none { part -> part == CURRENT || part == PARENT }
        val isWatched = isUsable && (isRecursive || names.size == 1)
        val path = names.fold(root) { parent, part -> parent.resolve(part) }.takeIf { isWatched }
        return path?.let { changed -> kinds[action]?.invoke(changed) ?: WatchEvent.Overflow(root) }
    }

    private companion object {
        const val NONE: Int = 0
        const val ADDED: Int = 1
        const val REMOVED: Int = 2
        const val MODIFIED: Int = 3
        const val RENAMED_OLD: Int = 4
        const val RENAMED_NEW: Int = 5
    }
}
