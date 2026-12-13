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

package com.davils.katalog.files

/**
 * What the backend of a [Disk] guarantees, so that a caller can refuse to run where a guarantee it needs is
 * missing instead of relying on it silently.
 *
 * @property backend what carries out the operations.
 * @property isAccessConfined whether opening, reading, writing, renaming, deleting and inspecting inside
 * [DiskDirectory.confined] work relative to its open directory without following a link, so that swapping a directory
 * on the way for a link never redirects them. It is `true` for the backends of POSIX and Windows, natively and on the
 * JVM with the native library, and for the JDK where its default file system hands out a `SecureDirectoryStream`, on
 * Linux and macOS, determined once by opening such a stream; even then the JDK reads the target of a link, checks
 * access, reads the attributes of an open file and changes an owner by path. Where it is `false`, as under the JDK on
 * Windows, every path inside the block is resolved as text and a concurrent change of the disk can redirect any
 * operation; `katalog-local` refuses to run on such a disk.
 * @property isConfined whether every operation inside [DiskDirectory.confined], creating included, works relative to
 * its open directory without following a link, so that swapping a directory for a link never redirects it; it implies
 * [isAccessConfined]. Where it is `false` and [isAccessConfined] is `true`, creating directories and links goes through
 * the path of the directory, which a concurrent change can redirect, and so do the steps that move an entry without
 * replacing, as [MoveOptions] describes.
 * @property hasPosixAttributes whether POSIX permissions, owners and groups are read and written.
 * @property hasDosAttributes whether the attributes of Windows are read and written.
 * @property isNativeWatch whether [DiskDirectory.changes] is fed by the operating system rather than by polling.
 * @since 2.0.0
 */
public class FilesCapabilities internal constructor(
    public val backend: FilesBackend,
    public val isAccessConfined: Boolean,
    public val isConfined: Boolean,
    public val hasPosixAttributes: Boolean,
    public val hasDosAttributes: Boolean,
    public val isNativeWatch: Boolean,
) {
    private val facts: List<Any> get() = listOf(
        backend,
        isAccessConfined,
        isConfined,
        hasPosixAttributes,
        hasDosAttributes,
        isNativeWatch,
    )

    override fun equals(other: Any?): Boolean = other is FilesCapabilities && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "FilesCapabilities(backend=$backend, isAccessConfined=$isAccessConfined, " +
        "isConfined=$isConfined, hasPosixAttributes=$hasPosixAttributes, hasDosAttributes=$hasDosAttributes, " +
        "isNativeWatch=$isNativeWatch)"
}
