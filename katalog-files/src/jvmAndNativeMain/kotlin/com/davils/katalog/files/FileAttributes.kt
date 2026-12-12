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

internal class FileAttributes(
    val type: FileType,
    val size: Long,
    val times: FileTimes,
    val key: FileKey?,
    permissions: Set<PosixPermission>?,
    val owner: String?,
    val group: String?,
    dosAttributes: Set<DosAttribute>?,
    val linkCount: Long?,
) {
    val permissions: Set<PosixPermission>? = permissions?.immutableSet()

    val dosAttributes: Set<DosAttribute>? = dosAttributes?.immutableSet()

    val lastModified: Instant get() = times.lastModified

    val lastAccess: Instant get() = times.lastAccess

    val creation: Instant? get() = times.creation

    val isRegularFile: Boolean get() = type == FileType.RegularFile

    val isDirectory: Boolean get() = type == FileType.Directory

    val isSymbolicLink: Boolean get() = type == FileType.SymbolicLink

    val isOther: Boolean get() = type == FileType.Other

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
