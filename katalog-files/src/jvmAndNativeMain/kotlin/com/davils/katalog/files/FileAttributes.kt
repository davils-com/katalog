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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.FileTimes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

private const val NONE: String = "none"

/**
 * What the disk reports about an entry: the union of the basic, the POSIX and the DOS attributes of `java.nio`.
 *
 * Attributes are a snapshot taken when they were read; they never change. The POSIX attributes are `null` on Windows
 * and the DOS attributes `null` on POSIX.
 *
 * @property type what the entry is.
 * @property size the length of a regular file in bytes; for other entries what the disk reports.
 * @param times when the entry was last modified, last read and created, exposed as [lastModified], [lastAccess] and
 * [creation].
 * @property key the identity of the file on its disk, or `null` where the backend cannot read it.
 * @param permissions the POSIX permissions, kept as an immutable copy in [permissions], or `null` on Windows.
 * @property owner the name of the owner, or its number where no name is known, or `null` where none is read.
 * @property group the name of the group, or its number where no name is known, or `null` where none is read.
 * @param dosAttributes the attributes of Windows, kept as an immutable copy in [dosAttributes], or `null` on POSIX.
 * @property linkCount the number of hard links of the file, or `null` where the backend cannot read it.
 * @since 2.0.0
 */
public class FileAttributes internal constructor(
    public val type: FileType,
    public val size: Long,
    internal val times: FileTimes,
    public val key: FileKey?,
    permissions: Set<PosixPermission>?,
    public val owner: String?,
    public val group: String?,
    dosAttributes: Set<DosAttribute>?,
    public val linkCount: Long?,
) {
    /**
     * The POSIX permissions, or `null` on Windows.
     *
     * @since 2.0.0
     */
    public val permissions: Set<PosixPermission>? = permissions?.immutableSet()

    /**
     * The attributes of Windows, or `null` on POSIX.
     *
     * @since 2.0.0
     */
    public val dosAttributes: Set<DosAttribute>? = dosAttributes?.immutableSet()

    /**
     * When the content was last changed.
     *
     * @since 2.0.0
     */
    public val lastModified: Instant get() = times.lastModified

    /**
     * When the content was last read, as far as the file store records it.
     *
     * @since 2.0.0
     */
    public val lastAccess: Instant get() = times.lastAccess

    /**
     * When the entry was created, or `null` where the file store does not record it.
     *
     * @since 2.0.0
     */
    public val creation: Instant? get() = times.creation

    /**
     * Whether the entry is a regular file.
     *
     * @since 2.0.0
     */
    public val isRegularFile: Boolean get() = type == FileType.RegularFile

    /**
     * Whether the entry is a directory.
     *
     * @since 2.0.0
     */
    public val isDirectory: Boolean get() = type == FileType.Directory

    /**
     * Whether the entry is a symbolic link.
     *
     * @since 2.0.0
     */
    public val isSymbolicLink: Boolean get() = type == FileType.SymbolicLink

    /**
     * Whether the entry is neither a regular file, a directory nor a symbolic link.
     *
     * @since 2.0.0
     */
    public val isOther: Boolean get() = type == FileType.Other

    private val facts: List<Any?>
        get() = listOf(
            type,
            size,
            times,
            key,
            permissions,
            owner,
            group,
            dosAttributes,
            linkCount,
        )

    override fun equals(other: Any?): Boolean = other is FileAttributes && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "FileAttributes(type=$type, size=$size, lastModified=$lastModified, " +
        "key=${key ?: NONE}, permissions=${permissions ?: NONE}, owner=${shown(owner)}, group=${shown(group)}, " +
        "dosAttributes=${dosAttributes ?: NONE})"

    private fun shown(name: String?): String = name?.let(SafeText::quoted) ?: NONE
}
