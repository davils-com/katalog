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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FilePermission
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.files.FileInfo
import com.davils.katalog.files.FileType
import kotlin.time.Instant

private const val POSIX_MASK: Int = 0x1FF

internal object ProviderConversions {
    private val kinds: Map<FileType, FileKind> = mapOf(
        FileType.RegularFile to FileKind.File,
        FileType.Directory to FileKind.Directory,
        FileType.SymbolicLink to FileKind.SymbolicLink,
        FileType.Other to FileKind.Other,
    )

    private val writing: List<FilePermission> =
        listOf(FilePermission.OwnerWrite, FilePermission.GroupWrite, FilePermission.OthersWrite)

    fun kindOf(info: FileInfo): FileKind = kinds.getValue(info.type)

    fun attributesOf(info: FileInfo, name: String?, linkTarget: String?): FileAttributes {
        val kind = kindOf(info)
        val permissions = HostAttributes.permissionsOf(info)
        return FileAttributes(
            kind = kind,
            size = info.size.bytes.takeIf { kind == FileKind.File } ?: 0L,
            modifiedAt = Instant.fromEpochMilliseconds(info.lastModified.toEpochMilliseconds()),
            permissions = permissions,
            isHidden = name?.startsWith('.') == true,
            isReadOnly = FilePermission.OwnerWrite !in permissions,
            linkTarget = linkTarget,
        )
    }

    fun modeOf(granted: FilePermissions): Int {
        val posix = granted.without(writing.takeIf { FilePermission.ReadOnly in granted }.orEmpty())
        return posix.bits and FilePermissions.posix(POSIX_MASK).bits
    }

    fun windowsPermissionsOf(isReadOnly: Boolean, isDirectory: Boolean): FilePermissions {
        val granted = listOfNotNull(
            FilePermission.OwnerRead,
            FilePermission.OwnerWrite.takeIf { !isReadOnly },
            FilePermission.OwnerExecute.takeIf { isDirectory },
        )
        return FilePermissions.of(granted)
    }
}
