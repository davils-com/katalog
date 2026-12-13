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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.FileTimes

private const val SETTABLE: Int = NtConstants.ATTRIBUTE_READONLY or NtConstants.ATTRIBUTE_HIDDEN or
    NtConstants.ATTRIBUTE_SYSTEM or NtConstants.ATTRIBUTE_ARCHIVE or NtConstants.ATTRIBUTE_TEMPORARY or
    NtConstants.ATTRIBUTE_NOT_CONTENT_INDEXED

private val dosBits: Map<DosAttribute, Int> = mapOf(
    DosAttribute.ReadOnly to NtConstants.ATTRIBUTE_READONLY,
    DosAttribute.Hidden to NtConstants.ATTRIBUTE_HIDDEN,
    DosAttribute.System to NtConstants.ATTRIBUTE_SYSTEM,
    DosAttribute.Archive to NtConstants.ATTRIBUTE_ARCHIVE,
)

internal class NtStat(
    val creation: Long,
    val lastAccess: Long,
    val lastWrite: Long,
    val size: Long,
    val attributes: Int,
    val reparseTag: Int,
    val linkCount: Int,
) {
    private val isReparsePoint: Boolean get() = attributes and NtConstants.ATTRIBUTE_REPARSE_POINT != 0

    val isLink: Boolean get() = isReparsePoint && reparseTag and NtConstants.TAG_NAME_SURROGATE != 0

    val isReadOnly: Boolean get() = attributes and NtConstants.ATTRIBUTE_READONLY != 0

    val type: FileType
        get() {
            val isSymbolicLink = isReparsePoint && reparseTag == NtConstants.TAG_SYMLINK
            val isOther = isLink || attributes and NtConstants.ATTRIBUTE_DEVICE != 0
            val isDirectory = attributes and NtConstants.ATTRIBUTE_DIRECTORY != 0
            return FileType.SymbolicLink.takeIf { isSymbolicLink }
                ?: FileType.Other.takeIf { isOther }
                ?: FileType.Directory.takeIf { isDirectory }
                ?: FileType.RegularFile
        }

    fun attributesWith(key: String?, owner: String? = null): FileAttributes = FileAttributes(
        type = type,
        size = size,
        times = FileTimes(
            lastModified = NtTicks.instantOf(lastWrite),
            lastAccess = NtTicks.instantOf(lastAccess),
            creation = NtTicks.instantOf(creation),
        ),
        key = key?.let(::FileKey),
        permissions = null,
        owner = owner,
        group = null,
        dosAttributes = dosBits.filterValues { bit -> attributes and bit != 0 }.keys,
        linkCount = linkCount.toUInt().toLong(),
    )

    fun attributesChanged(attribute: DosAttribute, isEnabled: Boolean): Int {
        val bit = dosBits.getValue(attribute)
        val settable = attributes and SETTABLE
        val cleared = settable and bit.inv()
        val changed = (settable or bit).takeIf { isEnabled } ?: cleared
        return changed.takeUnless { bits -> bits == 0 } ?: NtConstants.ATTRIBUTE_NORMAL
    }
}
