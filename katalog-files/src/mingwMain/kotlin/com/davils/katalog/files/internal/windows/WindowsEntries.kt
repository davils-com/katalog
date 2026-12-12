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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.ReparsePoints
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.toKStringFromUtf16
import kotlinx.cinterop.value
import platform.windows.CREATE_ALWAYS
import platform.windows.CREATE_NEW
import platform.windows.CloseHandle
import platform.windows.CreateFileW
import platform.windows.DeviceIoControl
import platform.windows.ERROR_ACCESS_DENIED
import platform.windows.ERROR_FILE_NOT_FOUND
import platform.windows.ERROR_NO_MORE_FILES
import platform.windows.FILE_APPEND_DATA
import platform.windows.FILE_ATTRIBUTE_DIRECTORY
import platform.windows.FILE_ATTRIBUTE_NORMAL
import platform.windows.FILE_ATTRIBUTE_READONLY
import platform.windows.FILE_ATTRIBUTE_REPARSE_POINT
import platform.windows.FILE_EXECUTE
import platform.windows.FILE_FLAG_OPEN_REPARSE_POINT
import platform.windows.FILE_FLAG_WRITE_THROUGH
import platform.windows.FILE_READ_ATTRIBUTES
import platform.windows.FILE_READ_DATA
import platform.windows.FILE_WRITE_DATA
import platform.windows.FIND_FIRST_EX_LARGE_FETCH
import platform.windows.FSCTL_GET_REPARSE_POINT
import platform.windows.FindClose
import platform.windows.FindFirstFileExW
import platform.windows.FindNextFileW
import platform.windows.GENERIC_READ
import platform.windows.GENERIC_WRITE
import platform.windows.GetFileAttributesW
import platform.windows.INVALID_FILE_ATTRIBUTES
import platform.windows.MAXIMUM_REPARSE_DATA_BUFFER_SIZE
import platform.windows.OPEN_ALWAYS
import platform.windows.OPEN_EXISTING
import platform.windows.TRUNCATE_EXISTING
import platform.windows._FINDEX_INFO_LEVELS
import platform.windows._FINDEX_SEARCH_OPS
import platform.windows._WIN32_FIND_DATAW

private const val CURRENT: String = "."
private const val PARENT: String = ".."
private const val EVERY_NAME: String = "*"

@DavilsPlatformBinding
internal object WindowsEntries {
    private val accessRights: Map<AccessMode, Int> = mapOf(
        AccessMode.Read to FILE_READ_DATA,
        AccessMode.Write to FILE_WRITE_DATA,
        AccessMode.Execute to FILE_EXECUTE,
    )

    fun bitsOf(path: String): Raw<Int> {
        val bits = GetFileAttributesW(WindowsPaths.extended(path))
        return WindowsErrors.checked(bits != INVALID_FILE_ATTRIBUTES) { bits.toInt() }
    }

    fun isDirectoryLink(path: String): Boolean {
        val bits = bitsOf(path).valueOrNull() ?: return false
        val link = FILE_ATTRIBUTE_REPARSE_POINT or FILE_ATTRIBUTE_DIRECTORY
        return bits and link == link
    }

    fun openFile(path: String, request: OpenRequest): Raw<Handle> {
        val isOwnerOnly = request.isCreating && request.permissions != null
        val opened = WindowsSecurity.ownerOnly(isOwnerOnly, isDirectory = false) { security ->
            val handle = CreateFileW(
                WindowsPaths.extended(path),
                accessOf(request),
                WindowsInfo.SHARE_ALL,
                security,
                dispositionOf(request),
                flagsOf(request),
                null,
            )
            WindowsInfo.handleOf(handle)
        }
        return refusedLink(opened, request).recoverDirectory(path)
    }

    fun names(path: String, limit: Int): Raw<List<String>> = memScoped {
        val data = alloc<_WIN32_FIND_DATAW>()
        val pattern = WindowsPaths.child(WindowsPaths.extended(path), EVERY_NAME)
        val search = FindFirstFileExW(
            pattern,
            _FINDEX_INFO_LEVELS.FindExInfoBasic,
            data.ptr,
            _FINDEX_SEARCH_OPS.FindExSearchNameMatch,
            null,
            FIND_FIRST_EX_LARGE_FETCH.toUInt(),
        )
        WindowsInfo.handleOf(search).then { handle ->
            try {
                listed(handle, data, limit)
            } finally {
                FindClose(handle)
            }
        }
    }

    fun access(path: String, mode: AccessMode, isDirectory: Boolean, bits: Int): Raw<Boolean> {
        val isReadOnly = mode == AccessMode.Write && !isDirectory && bits and FILE_ATTRIBUTE_READONLY != 0
        if (isReadOnly) return Raw.Ok(false)
        val rights = accessRights.getValue(mode).toUInt()
        val opened = WindowsInfo.opened(path, rights, isFollowingLinks = true)
        val isDenied = opened is Raw.Failed && opened.code == ERROR_ACCESS_DENIED
        return Raw.Ok(false).takeIf { isDenied } ?: opened.then { handle ->
            CloseHandle(handle)
            Raw.Ok(true)
        }
    }

    fun readLink(path: String): Raw<String> =
        WindowsInfo.opened(path, FILE_READ_ATTRIBUTES.toUInt(), isFollowingLinks = false).then { handle ->
            try {
                reparseData(handle)
            } finally {
                CloseHandle(handle)
            }
        }

    private fun reparseData(handle: Handle): Raw<String> = memScoped {
        val buffer = allocArray<ByteVar>(MAXIMUM_REPARSE_DATA_BUFFER_SIZE)
        val returned = alloc<UIntVar>()
        val isRead = DeviceIoControl(
            handle,
            FSCTL_GET_REPARSE_POINT.toUInt(),
            null,
            0u,
            buffer,
            MAXIMUM_REPARSE_DATA_BUFFER_SIZE.toUInt(),
            returned.ptr,
            null,
        ) != 0
        val length = returned.value.toInt()
        WindowsErrors.checked(isRead) { buffer.readBytes(length) }.then { bytes -> ReparsePoints.target(bytes, length) }
    }

    private fun listed(handle: Handle, data: _WIN32_FIND_DATAW, limit: Int): Raw<List<String>> {
        val names = ArrayList<String>()
        var isMore = true
        while (isMore && names.size <= limit) {
            val name = data.cFileName.toKStringFromUtf16()
            if (name != CURRENT && name != PARENT) names.add(name)
            isMore = FindNextFileW(handle, data.ptr) != 0
        }
        val code = WindowsErrors.code()
        val isFailed = isMore.not() && code != ERROR_NO_MORE_FILES && code != ERROR_FILE_NOT_FOUND
        if (isFailed) return WindowsErrors.failed(code)
        return Raw.Ok(names).takeIf { names.size <= limit } ?: FileError.LimitExceeded.failed()
    }

    private fun refusedLink(opened: Raw<Handle>, request: OpenRequest): Raw<Handle> {
        if (request.isFollowingLinks) return opened
        return opened.then { handle ->
            val isLink = WindowsInfo.attributesOf(handle).valueOrNull()?.type == FileType.SymbolicLink
            if (isLink) CloseHandle(handle)
            FileError.LinkLoop.failed().takeIf { isLink } ?: Raw.Ok(handle)
        }
    }

    private fun Raw<Handle>.recoverDirectory(path: String): Raw<Handle> {
        val isDenied = this is Raw.Failed && code == ERROR_ACCESS_DENIED
        val isDirectory = isDenied && isDirectoryAt(path)
        return FileError.IsDirectory.failed().takeIf { isDirectory } ?: this
    }

    private fun isDirectoryAt(path: String): Boolean {
        val found = WindowsInfo.attributes(path, isFollowingLinks = true)
        return found.valueOrNull()?.isDirectory == true
    }

    private fun accessOf(request: OpenRequest): UInt {
        val read = GENERIC_READ.takeIf { request.isReading } ?: 0u
        val write = GENERIC_WRITE.toUInt().takeIf { request.isWriting && !request.isAppending } ?: 0u
        val append = FILE_APPEND_DATA.toUInt().takeIf { request.isAppending } ?: 0u
        return read or write or append or FILE_READ_ATTRIBUTES.toUInt()
    }

    private fun dispositionOf(request: OpenRequest): UInt {
        val isReplacing = request.isCreating && request.isTruncating
        val disposition = CREATE_NEW.takeIf { request.isExclusive }
            ?: CREATE_ALWAYS.takeIf { isReplacing }
            ?: OPEN_ALWAYS.takeIf { request.isCreating }
            ?: TRUNCATE_EXISTING.takeIf { request.isTruncating }
            ?: OPEN_EXISTING
        return disposition.toUInt()
    }

    private fun flagsOf(request: OpenRequest): UInt {
        val reparse = FILE_FLAG_OPEN_REPARSE_POINT.toUInt().takeUnless { request.isFollowingLinks } ?: 0u
        val isSyncing = request.isSyncing || request.isDataSyncing
        val through = FILE_FLAG_WRITE_THROUGH.takeIf { isSyncing } ?: 0u
        return FILE_ATTRIBUTE_NORMAL.toUInt() or reparse or through
    }
}
