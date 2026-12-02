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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.core

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.internal.snapshot.EntryFacts
import com.davils.katalog.core.internal.snapshot.NodeTable
import com.davils.katalog.core.internal.snapshot.Snapshot
import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * An entry as the snapshot of a file system saw it: its path, its attributes and its [modificationStamp].
 *
 * An entry is a value of the moment it was read. [isValid] tells whether the snapshot still holds the same version
 * of it; an entry whose node was dropped and reused for another entry is never mistaken for it, because every node
 * carries a generation.
 *
 * @since 1.0.0
 */
public class FileEntry internal constructor(
    private val snapshot: Snapshot,
    facts: EntryFacts,
) {
    private val ref = facts.ref

    /**
     * The path of the entry.
     *
     * @since 1.0.0
     */
    public val path: Path = facts.path

    /**
     * The attributes the snapshot held.
     *
     * @since 1.0.0
     */
    public val attributes: FileAttributes = facts.attributes

    /**
     * The version of the content the snapshot held.
     *
     * @since 1.0.0
     */
    public val modificationStamp: ModificationStamp = facts.stamp

    private val facts: List<Any> get() = listOf(path, modificationStamp)

    /**
     * The last name of the path, or `null` for a root.
     *
     * @since 1.0.0
     */
    public val name: String? get() = path.name

    /**
     * Whether the entry is a directory.
     *
     * @since 1.0.0
     */
    public val isDirectory: Boolean get() = attributes.isDirectory

    /**
     * Whether the entry is a regular file.
     *
     * @since 1.0.0
     */
    public val isFile: Boolean get() = attributes.isFile

    /**
     * Whether the snapshot still holds this entry with the same [modificationStamp].
     *
     * @since 1.0.0
     */
    public val isValid: Boolean
        get() = snapshot.locked {
            val id = resolve(ref)
            id != NodeTable.NONE && stampOf(id) == modificationStamp.value
        }

    /**
     * The entry of the parent as the snapshot holds it now, or `null` for a root or a parent it does not hold.
     *
     * @since 1.0.0
     */
    public val parent: FileEntry?
        get() {
            val parentPath = path.parent ?: return null
            return snapshot.locked { entryAt(find(parentPath)) }?.let { found -> FileEntry(snapshot, found) }
        }

    /**
     * Returns the entries the snapshot holds directly below this directory, or `null` if it never listed the
     * directory or no longer holds it.
     *
     * @return the children, ordered by their names as the mount compares them, or `null`.
     * @since 1.0.0
     */
    public fun children(): List<FileEntry>? {
        val facts = snapshot.locked {
            val id = resolve(ref)
            id.takeIf { isLoaded(id) }?.let { found -> entriesBelow(found) }
        }
        return facts?.map { found -> FileEntry(snapshot, found) }
    }

    override fun equals(other: Any?): Boolean = other is FileEntry && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the entry with its path escaped and shortened by `SafeText`.
     *
     * @return the entry.
     * @since 1.0.0
     */
    override fun toString(): String =
        "FileEntry(${SafeText.quoted(path.toString())}, ${attributes.kind}, stamp=$modificationStamp)"
}
