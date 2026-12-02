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

package com.davils.katalog.core.file

import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

/**
 * What a provider reports about an entry.
 *
 * Attributes are immutable and created by providers; they are what the snapshot of a file system compares to decide
 * whether the content of a file changed: its [kind], [size] and [modifiedAt].
 *
 * @property kind what the entry is.
 * @property size the size of the content in bytes, `0` for a directory; never negative.
 * @property modifiedAt when the content was last changed.
 * @property createdAt when the entry was created, or `null` if the provider does not know.
 * @property permissions the permissions of the entry, or `null` if the provider has none.
 * @property isHidden whether the entry is hidden.
 * @property isReadOnly whether the entry may not be written.
 * @property linkTarget the target of a symbolic link as the provider stores it, at most
 * [FileSystemLimits.MAX_LINK_TARGET_LENGTH] characters, or `null` for every other kind.
 * @throws IllegalArgumentException if [size] is negative or [linkTarget] is too long.
 * @since 1.0.0
 */
public class FileAttributes(
    public val kind: FileKind,
    public val size: Long,
    public val modifiedAt: Instant,
    public val createdAt: Instant? = null,
    public val permissions: FilePermissions? = null,
    public val isHidden: Boolean = false,
    public val isReadOnly: Boolean = false,
    public val linkTarget: String? = null,
) {
    init {
        require(size >= 0L) { "The size of an entry must not be negative" }
        require(linkTarget == null || linkTarget.length <= FileSystemLimits.MAX_LINK_TARGET_LENGTH) {
            "The target of a link is longer than ${FileSystemLimits.MAX_LINK_TARGET_LENGTH} characters"
        }
    }

    /**
     * Whether the entry is a regular file.
     *
     * @since 1.0.0
     */
    public val isFile: Boolean get() = kind == FileKind.File

    /**
     * Whether the entry is a directory.
     *
     * @since 1.0.0
     */
    public val isDirectory: Boolean get() = kind == FileKind.Directory

    /**
     * Whether the entry is a symbolic link.
     *
     * @since 1.0.0
     */
    public val isSymbolicLink: Boolean get() = kind == FileKind.SymbolicLink

    private val facts: List<Any?>
        get() = listOf(kind, size, modifiedAt, createdAt, permissions, isHidden, isReadOnly, linkTarget)

    override fun equals(other: Any?): Boolean = other is FileAttributes && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the attributes with the target of a link escaped and shortened by `SafeText`.
     *
     * @return the attributes.
     * @since 1.0.0
     */
    override fun toString(): String = "FileAttributes(kind=$kind, size=$size, modifiedAt=$modifiedAt" +
        linkTarget?.let { target -> ", linkTarget=${SafeText.quoted(target)}" }.orEmpty() +
        ")"
}
