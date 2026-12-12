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

@file:OptIn(ExperimentalForeignApi::class, DavilsInternal::class)

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.FileTimes
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.ReparsePoints
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.sizeOf
import platform.windows.CloseHandle
import platform.windows.CreateFileW
import platform.windows.FILE_ATTRIBUTE_ARCHIVE
import platform.windows.FILE_ATTRIBUTE_DEVICE
import platform.windows.FILE_ATTRIBUTE_DIRECTORY
import platform.windows.FILE_ATTRIBUTE_HIDDEN
import platform.windows.FILE_ATTRIBUTE_READONLY
import platform.windows.FILE_ATTRIBUTE_REPARSE_POINT
import platform.windows.FILE_ATTRIBUTE_SYSTEM
import platform.windows.FILE_FLAG_BACKUP_SEMANTICS
import platform.windows.FILE_FLAG_OPEN_REPARSE_POINT
import platform.windows.FILE_READ_ATTRIBUTES
import platform.windows.FILE_SHARE_DELETE
import platform.windows.FILE_SHARE_READ
import platform.windows.FILE_SHARE_WRITE
import platform.windows.GetFileInformationByHandle
import platform.windows.GetFileInformationByHandleEx
import platform.windows.OPEN_EXISTING
import platform.windows._BY_HANDLE_FILE_INFORMATION
import platform.windows._FILE_ATTRIBUTE_TAG_INFO
import platform.windows._FILE_INFO_BY_HANDLE_CLASS

@DavilsPlatformBinding
internal object WindowsInfo {
    val SHARE_ALL: UInt = (FILE_SHARE_READ or FILE_SHARE_WRITE or FILE_SHARE_DELETE).toUInt()
    private const val INVALID_HANDLE: Long = -1

    private val dosBits: Map<DosAttribute, Int> = mapOf(
        DosAttribute.ReadOnly to FILE_ATTRIBUTE_READONLY,
        DosAttribute.Hidden to FILE_ATTRIBUTE_HIDDEN,
        DosAttribute.System to FILE_ATTRIBUTE_SYSTEM,
        DosAttribute.Archive to FILE_ATTRIBUTE_ARCHIVE,
    )

    fun bitOf(attribute: DosAttribute): Int = dosBits.getValue(attribute)

    fun opened(path: String, access: UInt, isFollowingLinks: Boolean): Raw<Handle> {
        val reparse = FILE_FLAG_OPEN_REPARSE_POINT.takeUnless { isFollowingLinks } ?: 0
        val flags = (FILE_FLAG_BACKUP_SEMANTICS or reparse).toUInt()
        val handle = CreateFileW(
            WindowsPaths.extended(path),
            access,
            SHARE_ALL,
            null,
            OPEN_EXISTING.toUInt(),
            flags,
            null,
        )
        return handleOf(handle)
    }

    fun handleOf(handle: Handle?): Raw<Handle> {
        val valid =
            handle?.takeIf { found -> found.rawValue.toLong() != INVALID_HANDLE } ?: return WindowsErrors.failed()
        return Raw.Ok(valid)
    }

    fun attributes(path: String, isFollowingLinks: Boolean): Raw<FileAttributes> =
        opened(path, FILE_READ_ATTRIBUTES.toUInt(), isFollowingLinks).then { handle ->
            try {
                attributesOf(handle)
            } finally {
                CloseHandle(handle)
            }
        }

    fun attributesOf(handle: Handle): Raw<FileAttributes> = memScoped {
        val info = alloc<_BY_HANDLE_FILE_INFORMATION>()
        val tag = alloc<_FILE_ATTRIBUTE_TAG_INFO>()
        val isRead = GetFileInformationByHandle(handle, info.ptr) != 0
        val isTagged = isRead &&
            GetFileInformationByHandleEx(
                handle,
                _FILE_INFO_BY_HANDLE_CLASS.FileAttributeTagInfo,
                tag.ptr,
                sizeOf<_FILE_ATTRIBUTE_TAG_INFO>().toUInt(),
            ) != 0
        WindowsErrors.checked(isTagged) { attributesOf(info, tag.ReparseTag.toLong()) }
    }

    private fun attributesOf(info: _BY_HANDLE_FILE_INFORMATION, tag: Long): FileAttributes {
        val bits = info.dwFileAttributes.toInt()
        val high = info.nFileSizeHigh.toLong() shl Int.SIZE_BITS
        val size = high or info.nFileSizeLow.toLong()
        val key = "${info.dwVolumeSerialNumber}:${info.nFileIndexHigh}:${info.nFileIndexLow}"
        return FileAttributes(
            type = typeOf(bits, tag),
            size = size,
            times = FileTimes(
                lastModified = WindowsTimes.instantOf(info.ftLastWriteTime),
                lastAccess = WindowsTimes.instantOf(info.ftLastAccessTime),
                creation = WindowsTimes.instantOf(info.ftCreationTime),
            ),
            key = FileKey(key),
            permissions = null,
            owner = null,
            group = null,
            dosAttributes = dosBits.filterValues { bit -> bits and bit != 0 }.keys,
            linkCount = info.nNumberOfLinks.toLong(),
        )
    }

    private fun typeOf(bits: Int, tag: Long): FileType {
        val isReparse = bits and FILE_ATTRIBUTE_REPARSE_POINT != 0
        val isLink = isReparse && tag == ReparsePoints.SYMLINK_TAG
        val isOther = isReparse || bits and FILE_ATTRIBUTE_DEVICE != 0
        val isDirectory = bits and FILE_ATTRIBUTE_DIRECTORY != 0
        return FileType.SymbolicLink.takeIf { isLink }
            ?: FileType.Other.takeIf { isOther }
            ?: FileType.Directory.takeIf { isDirectory }
            ?: FileType.RegularFile
    }
}
