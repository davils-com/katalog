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

private const val SEPARATOR: Char = '/'
private const val CURRENT: String = "."
private const val PARENT: String = ".."

internal class FsEventsChanges(
    private val root: FilePath,
    realRoot: String,
    private val isRecursive: Boolean,
    private val exists: (FilePath) -> Boolean,
) {
    private val prefixes: List<String> = listOf(root.toString(), realRoot).map { prefix -> prefix.trimEnd(SEPARATOR) }

    fun decode(records: List<FsEventsRecord>?): List<WatchEvent> {
        val overflow = listOf(WatchEvent.Overflow(root))
        val events = records?.flatMap { record -> eventsOf(record) ?: overflow }
        return events?.distinct() ?: overflow
    }

    private fun eventsOf(record: FsEventsRecord): List<WatchEvent>? {
        val isDropped = has(flags = record.flags, flag = DROPPED or ROOT_CHANGED)
        val names = namesOf(record.path).takeUnless { isDropped } ?: return null
        val isWatched = names.isNotEmpty() && (isRecursive || names.size == 1)
        val path = names.fold(root) { parent, name -> parent.resolve(name) }.takeIf { isWatched }
        return path?.let { changed -> kindsOf(record.flags, changed) }.orEmpty()
    }

    private fun kindsOf(flags: Int, path: FilePath): List<WatchEvent> = listOfNotNull(
        WatchEvent.Created(path).takeIf { has(flags, ITEM_CREATED) },
        WatchEvent.Deleted(path).takeIf { has(flags, ITEM_REMOVED) },
        renameOf(flags, path),
        WatchEvent.Modified(path).takeIf { has(flags, ITEM_MODIFIED or ATTRIBUTES) },
    )

    private fun renameOf(flags: Int, path: FilePath): WatchEvent? {
        val isRenamed = has(flags, ITEM_RENAMED)
        val event = WatchEvent.Created(path).takeIf { exists(path) } ?: WatchEvent.Deleted(path)
        return event.takeIf { isRenamed }
    }

    private fun namesOf(path: String): List<String>? {
        val prefix = prefixes.firstOrNull { candidate -> path == candidate || path.startsWith(candidate + SEPARATOR) }
        val relative = prefix?.let { found -> path.removePrefix(found) }
        val parts = relative?.split(SEPARATOR)
        val names = parts?.filter(String::isNotEmpty)
        val isValid = names?.none { name -> name == CURRENT || name == PARENT } == true
        return names.takeIf { isValid }
    }

    private fun has(flags: Int, flag: Int): Boolean = flags and flag != 0

    private companion object {
        const val MUST_SCAN_SUBDIRS: Int = 0x1
        const val USER_DROPPED: Int = 0x2
        const val KERNEL_DROPPED: Int = 0x4
        const val ROOT_CHANGED: Int = 0x20
        const val ITEM_CREATED: Int = 0x100
        const val ITEM_REMOVED: Int = 0x200
        const val ITEM_INODE_META_MOD: Int = 0x400
        const val ITEM_RENAMED: Int = 0x800
        const val ITEM_MODIFIED: Int = 0x1000
        const val ITEM_FINDER_INFO_MOD: Int = 0x2000
        const val ITEM_CHANGE_OWNER: Int = 0x4000
        const val ITEM_XATTR_MOD: Int = 0x8000
        const val DROPPED: Int = MUST_SCAN_SUBDIRS or USER_DROPPED or KERNEL_DROPPED
        const val ATTRIBUTES: Int = ITEM_INODE_META_MOD or ITEM_FINDER_INFO_MOD or ITEM_CHANGE_OWNER or ITEM_XATTR_MOD
    }
}
