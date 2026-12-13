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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.size.DataSize
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

private const val NONE: String = "none"

/**
 * What a [Disk] knows about an entry, read at once by `info()` of a handle, the counterpart of the basic, POSIX and
 * DOS attributes of `java.nio.file.Files.readAttributes`.
 *
 * It is a snapshot: the entry may change as soon as it was read. It is immutable and safe to share between threads.
 *
 * @since 2.0.0
 */
public class FileInfo internal constructor(internal val attributes: FileAttributes) {
    /**
     * The type of the entry; a symbolic link is reported only where the link itself was asked about.
     *
     * @since 2.0.0
     */
    public val type: FileType get() = attributes.type

    /**
     * The length of a file; for a directory or a link what the file system reports for it.
     *
     * @since 2.0.0
     */
    public val size: DataSize get() = DataSize(attributes.size)

    /**
     * When the content was last changed.
     *
     * @since 2.0.0
     */
    public val lastModified: Instant get() = attributes.lastModified

    /**
     * When the content was last read, as far as the file store records it.
     *
     * @since 2.0.0
     */
    public val lastAccess: Instant get() = attributes.lastAccess

    /**
     * When the entry was created, or `null` where the file store does not record it.
     *
     * @since 2.0.0
     */
    public val created: Instant? get() = attributes.creation

    /**
     * The name of the owner on POSIX or the SID of the owner, such as `S-1-5-21-…-1001`, on Windows; `null` where
     * the backend does not read it, such as the JDK on Windows, or where the access list of the entry does not let it
     * be read.
     *
     * @since 2.0.0
     */
    public val owner: String? get() = attributes.owner

    /**
     * The name of the group, or `null` where the backend does not read it.
     *
     * @since 2.0.0
     */
    public val group: String? get() = attributes.group

    /**
     * The POSIX permissions, or `null` on Windows.
     *
     * @since 2.0.0
     */
    public val permissions: Permissions? get() = attributes.permissions?.let(Permissions::of)

    /**
     * The attributes of Windows, or `null` on POSIX.
     *
     * @since 2.0.0
     */
    public val dosAttributes: Set<DosAttribute>? get() = attributes.dosAttributes?.immutableSet()

    /**
     * The identity of the file on its disk, or `null` where the backend cannot tell it.
     *
     * @since 2.0.0
     */
    public val key: FileKey? get() = attributes.key

    /**
     * The number of hard links to the file, or `null` where the backend does not read it.
     *
     * @since 2.0.0
     */
    public val linkCount: Long? get() = attributes.linkCount

    /**
     * Whether the entry is a regular file.
     *
     * @since 2.0.0
     */
    public val isFile: Boolean get() = type == FileType.RegularFile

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
    public val isLink: Boolean get() = type == FileType.SymbolicLink

    /**
     * Whether the entry is neither a regular file, a directory nor a symbolic link, such as a device or a pipe.
     *
     * @since 2.0.0
     */
    public val isOther: Boolean get() = type == FileType.Other

    override fun equals(other: Any?): Boolean = other is FileInfo && attributes == other.attributes

    override fun hashCode(): Int = attributes.hashCode()

    override fun toString(): String = "FileInfo(type=$type, size=$size, lastModified=$lastModified, " +
        "key=${key ?: NONE}, permissions=${permissions ?: NONE}, owner=${shown(owner)}, group=${shown(group)}, " +
        "dosAttributes=${dosAttributes ?: NONE})"

    private fun shown(name: String?): String = name?.let(SafeText::quoted) ?: NONE
}
