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
 * @property isConfined whether every operation inside [DiskDirectory.confined], creating included, works relative to
 * its open directory without following a link, so that swapping a directory for a link never redirects it; where it is
 * `false`, creating directories and links goes through the path of the directory, which a concurrent change can
 * redirect.
 * @property hasPosixAttributes whether POSIX permissions, owners and groups are read and written.
 * @property hasDosAttributes whether the attributes of Windows are read and written.
 * @property isNativeWatch whether [DiskDirectory.changes] is fed by the operating system rather than by polling.
 * @since 2.0.0
 */
public class FilesCapabilities internal constructor(
    public val backend: FilesBackend,
    public val isConfined: Boolean,
    public val hasPosixAttributes: Boolean,
    public val hasDosAttributes: Boolean,
    public val isNativeWatch: Boolean,
) {
    private val facts: List<Any> get() = listOf(
        backend,
        isConfined,
        hasPosixAttributes,
        hasDosAttributes,
        isNativeWatch,
    )

    override fun equals(other: Any?): Boolean = other is FilesCapabilities && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "FilesCapabilities(backend=$backend, isConfined=$isConfined, " +
        "hasPosixAttributes=$hasPosixAttributes, hasDosAttributes=$hasDosAttributes, isNativeWatch=$isNativeWatch)"
}
