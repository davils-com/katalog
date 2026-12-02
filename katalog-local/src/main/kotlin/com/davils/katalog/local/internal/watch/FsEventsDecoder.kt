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

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.internal.host.NameRules
import java.nio.ByteBuffer

internal class FsEventsDecoder(roots: List<String>, private val exists: (List<String>) -> Boolean) {
    private val prefixes = roots.map { root -> root.trimEnd('/') }

    fun decode(buffer: ByteBuffer, length: Int): List<WatchHint> =
        FsEventsRecords.read(buffer, length)?.flatMap(::hintsOf) ?: listOf(WatchHint(WatchKind.Overflow, emptyList()))

    private fun hintsOf(record: FsEventsRecord): List<WatchHint> {
        val names = namesOf(record.path) ?: return listOf(WatchHint(WatchKind.Overflow, emptyList()))
        return streamHints(record.flags, names) ?: itemHints(record.flags, names)
    }

    private fun streamHints(flags: Int, names: List<String>): List<WatchHint>? {
        if (FsEventsFlags.has(flags, FsEventsFlags.DROPPED)) return listOf(WatchHint(WatchKind.Overflow, names))
        return listOf(
            WatchHint(WatchKind.RootChanged, emptyList()),
        ).takeIf { FsEventsFlags.has(flags, FsEventsFlags.ROOT_CHANGED) }
    }

    private fun itemHints(flags: Int, names: List<String>): List<WatchHint> {
        val isUsable = names.isNotEmpty() && names.all { name -> NameRules.isValid(name, PathStyle.Posix) }
        if (!isUsable) return emptyList()
        val isDirectory = true.takeIf { FsEventsFlags.has(flags, FsEventsFlags.ITEM_IS_DIR) }
            ?: false.takeIf { FsEventsFlags.has(flags, FsEventsFlags.ITEM_IS_FILE) }
        return kindsOf(flags, names).map { kind -> WatchHint(kind, names, isDirectory) }
    }

    private fun kindsOf(flags: Int, names: List<String>): List<WatchKind> = listOfNotNull(
        WatchKind.Created.takeIf { FsEventsFlags.has(flags, FsEventsFlags.ITEM_CREATED) },
        WatchKind.Removed.takeIf { FsEventsFlags.has(flags, FsEventsFlags.ITEM_REMOVED) },
        renameOf(flags, names),
        WatchKind.Modified.takeIf { FsEventsFlags.has(flags, FsEventsFlags.ITEM_MODIFIED) },
        WatchKind.Attributes.takeIf { FsEventsFlags.has(flags, FsEventsFlags.ATTRIBUTES) },
    )

    private fun renameOf(flags: Int, names: List<String>): WatchKind? {
        if (!FsEventsFlags.has(flags, FsEventsFlags.ITEM_RENAMED)) return null
        return WatchKind.RenamedTo.takeIf { exists(names) } ?: WatchKind.RenamedFrom
    }

    private fun namesOf(path: String): List<String>? {
        val prefix = prefixes.firstOrNull { candidate -> path == candidate || path.startsWith("$candidate/") }
        if (prefix == null) return null
        val relative = path.removePrefix(prefix)
        return relative.split('/').filter { name -> name.isNotEmpty() }
    }
}
