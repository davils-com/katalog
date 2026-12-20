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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toLong
import kotlinx.cinterop.value
import kotlinx.cinterop.wcstr
import platform.windows.FILE_ATTRIBUTE_NORMAL
import platform.windows.FILE_NAME_NORMALIZED
import platform.windows.FILE_SHARE_DELETE
import platform.windows.FILE_SHARE_READ
import platform.windows.FILE_SHARE_WRITE
import platform.windows.GetFinalPathNameByHandleW
import platform.windows.LocalFree
import platform.windows.VOLUME_NAME_DOS

@DavilsPlatformBinding
internal object Win32Handles : NtHandleApi {
    private const val OBJECT_ATTRIBUTES_SIZE: Int = 48
    private const val UNICODE_STRING_SIZE: Int = 16
    private const val ROOT_OFFSET: Int = 8
    private const val NAME_OFFSET: Int = 16
    private const val ATTRIBUTES_OFFSET: Int = 24
    private const val DESCRIPTOR_OFFSET: Int = 32
    private const val MAXIMUM_LENGTH_OFFSET: Int = 2
    private const val BUFFER_OFFSET: Int = 8
    private const val INT_SIZE: Int = 4
    private const val SHORT_SIZE: Int = 2
    private const val POINTER_SIZE: Int = 8
    private const val SDDL_REVISION: UInt = 1u
    private const val MAX_NAME_CHARACTERS: Int = 32_767

    private const val SHARE_ALL: UInt = (FILE_SHARE_READ or FILE_SHARE_WRITE or FILE_SHARE_DELETE).toUInt()

    private const val OPEN_FOR_BACKUP_INTENT: Int = 0x4000
    private const val ROOT_ACCESS: Int =
        NtConstants.FILE_READ_DATA or NtConstants.FILE_TRAVERSE or NtConstants.FILE_READ_ATTRIBUTES or
            NtConstants.SYNCHRONIZE

    private val ROOT_REQUEST: NtRequest = NtRequest(
        access = ROOT_ACCESS,
        disposition = NtConstants.FILE_OPEN,
        options = NtConstants.FILE_SYNCHRONOUS_IO_NONALERT or OPEN_FOR_BACKUP_INTENT,
        objectAttributes = NtConstants.OBJ_CASE_INSENSITIVE,
    )

    private val SEARCH_REQUEST: NtRequest = NtRequest(
        access = NtConstants.FILE_READ_ATTRIBUTES or NtConstants.SYNCHRONIZE,
        disposition = NtConstants.FILE_OPEN,
        options = NtConstants.FILE_SYNCHRONOUS_IO_NONALERT or OPEN_FOR_BACKUP_INTENT,
        objectAttributes = NtConstants.OBJ_CASE_INSENSITIVE,
    )

    override fun openRoot(path: String, isSearching: Boolean): Long {
        val native = WindowsPaths.native(path)
        val isRefused = native.length > MAX_NAME_CHARACTERS
        val request = SEARCH_REQUEST.takeIf { isSearching } ?: ROOT_REQUEST
        if (isRefused) return Win32Results.refused(Win32Results.FILENAME_TOO_LONG)
        return memScoped { opened(parent = 0, name = native, request = request, security = null) }
    }

    override fun openBeneath(parent: Long, name: String, request: NtRequest, descriptor: String): Long {
        val isRefused = name.length > MAX_NAME_CHARACTERS || parent <= 0
        val create = NtLibrary.createFile
        if (isRefused || create == null) return Win32Results.refused(refusalOf(isRefused))
        return memScoped {
            val security = alloc<COpaquePointerVar>()
            val described = described(descriptor, security.ptr)
            val opened = described.takeIf { code -> code < 0 } ?: opened(parent, name, request, security.value)
            LocalFree(security.value)
            opened
        }
    }

    override fun close(handle: Long): Long {
        val call = NtLibrary.closeHandle ?: return Win32Results.refused(Win32Results.PROCEDURE_NOT_FOUND)
        return Win32Results.status(call(Win32Results.handleOf(handle)))
    }

    override fun finalPath(handle: Long, target: ByteArray): Long = memScoped {
        val characters = target.size / SHORT_SIZE
        val text = allocArray<UShortVar>(characters)
        val flags = (FILE_NAME_NORMALIZED or VOLUME_NAME_DOS).toUInt()
        val written = GetFinalPathNameByHandleW(Win32Results.handleOf(handle), text, characters.toUInt(), flags)
        Win32Results.fitted(text, count = written.toInt(), target = target)
    }

    override fun currentUserSid(target: ByteArray): Long = Win32Sids.currentUser(target)

    private fun refusalOf(isRefused: Boolean): Long =
        Win32Results.INVALID_PARAMETER.takeIf { isRefused } ?: Win32Results.PROCEDURE_NOT_FOUND

    private fun MemScope.described(descriptor: String, target: COpaquePointer?): Long {
        val convert = NtLibrary.descriptorFromText
        val isMissing = convert == null && descriptor.isNotEmpty()
        val missing = Win32Results.refused(Win32Results.PROCEDURE_NOT_FOUND).takeIf { isMissing } ?: 0
        if (descriptor.isEmpty() || convert == null) return missing
        val text = descriptor.wcstr.getPointer(this)
        return Win32Results.checked(convert(text, SDDL_REVISION, target, null) != 0)
    }

    private fun MemScope.opened(parent: Long, name: String, request: NtRequest, security: COpaquePointer?): Long {
        val create = NtLibrary.createFile ?: return Win32Results.refused(Win32Results.PROCEDURE_NOT_FOUND)
        val unicode = allocArray<ByteVar>(UNICODE_STRING_SIZE)
        val bytes = (name.length * SHORT_SIZE).toLong()
        val text = name.wcstr.getPointer(this)
        val buffer = text.toLong().takeIf { name.isNotEmpty() } ?: 0L
        Win32Results.put(unicode, offset = 0, value = bytes, size = SHORT_SIZE)
        Win32Results.put(unicode, offset = MAXIMUM_LENGTH_OFFSET, value = bytes, size = SHORT_SIZE)
        Win32Results.put(unicode, offset = BUFFER_OFFSET, value = buffer, size = POINTER_SIZE)
        val attributes = allocArray<ByteVar>(OBJECT_ATTRIBUTES_SIZE)
        Win32Results.put(attributes, offset = 0, value = OBJECT_ATTRIBUTES_SIZE.toLong(), size = INT_SIZE)
        Win32Results.put(attributes, offset = ROOT_OFFSET, value = parent, size = POINTER_SIZE)
        Win32Results.put(attributes, offset = NAME_OFFSET, value = unicode.toLong(), size = POINTER_SIZE)
        Win32Results.put(attributes, ATTRIBUTES_OFFSET, request.objectAttributes.toLong(), size = INT_SIZE)
        Win32Results.put(attributes, DESCRIPTOR_OFFSET, security.toLong(), size = POINTER_SIZE)
        val status = allocArray<ByteVar>(Win32Results.IO_STATUS_SIZE)
        val handle = alloc<COpaquePointerVar>()
        val created = create(
            handle.ptr,
            request.access.toUInt(),
            attributes,
            status,
            null,
            FILE_ATTRIBUTE_NORMAL.toUInt(),
            SHARE_ALL,
            request.disposition.toUInt(),
            request.options.toUInt(),
            null,
            0u,
        )
        return Win32Results.status(created, value = handle.value.toLong())
    }
}
