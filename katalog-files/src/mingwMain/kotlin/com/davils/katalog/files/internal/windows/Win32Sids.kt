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
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.windows.CloseHandle
import platform.windows.GetCurrentProcess
import platform.windows.GetTokenInformation
import platform.windows.LocalFree
import platform.windows.OpenProcessToken
import platform.windows.TOKEN_QUERY
import platform.windows.TokenUser

@DavilsPlatformBinding
internal object Win32Sids {
    private const val FILE_OBJECT: Int = 1
    private const val OWNER_INFORMATION: UInt = 1u
    private const val TERMINATOR: UShort = 0u

    fun currentUser(target: ByteArray): Long = memScoped {
        val token = alloc<COpaquePointerVar>()
        val isOpened = OpenProcessToken(GetCurrentProcess(), TOKEN_QUERY.toUInt(), token.ptr) != 0
        val found = when (isOpened) {
            true -> userOf(token.value, target)
            false -> Win32Results.lastError()
        }
        if (isOpened) CloseHandle(token.value)
        found
    }

    fun owner(handle: Long, target: ByteArray): Long = memScoped {
        val query = NtLibrary.securityOf
        val sid = alloc<COpaquePointerVar>()
        val descriptor = alloc<COpaquePointerVar>()
        val code = query?.invoke(
            Win32Results.handleOf(handle),
            FILE_OBJECT,
            OWNER_INFORMATION,
            sid.ptr,
            null,
            null,
            null,
            descriptor.ptr,
        ) ?: Win32Results.PROCEDURE_NOT_FOUND.toUInt()
        val found = when (code == 0u) {
            true -> textOf(sid.value, target)
            false -> Win32Results.refused(code.toLong())
        }
        LocalFree(descriptor.value)
        found
    }

    private fun MemScope.userOf(token: COpaquePointer?, target: ByteArray): Long {
        val needed = alloc<UIntVar>()
        GetTokenInformation(token, TokenUser, null, 0u, needed.ptr)
        val size = needed.value
        val user = allocArray<ByteVar>(size.toInt())
        val isRead = size > 0u && GetTokenInformation(token, TokenUser, user, size, needed.ptr) != 0
        if (!isRead) return Win32Results.lastError()
        return textOf(user.reinterpret<COpaquePointerVar>().pointed.value, target)
    }

    private fun MemScope.textOf(sid: COpaquePointer?, target: ByteArray): Long {
        val convert = NtLibrary.sidToText
        val text = alloc<CPointerVar<UShortVar>>()
        val isConverted = convert != null && convert(sid, text.ptr) != 0
        val converted = text.value?.takeIf { isConverted } ?: return failureOf(isMissing = convert == null)
        val count = lengthOf(converted, limit = target.size / Short.SIZE_BYTES)
        val written = Win32Results.fitted(converted, count = count, target = target)
        LocalFree(converted)
        return written
    }

    private fun failureOf(isMissing: Boolean): Long =
        Win32Results.refused(Win32Results.PROCEDURE_NOT_FOUND).takeIf { isMissing } ?: Win32Results.lastError()

    private fun lengthOf(text: CPointer<UShortVar>, limit: Int): Int =
        (0 until limit).firstOrNull { index -> text[index] == TERMINATOR } ?: limit
}
