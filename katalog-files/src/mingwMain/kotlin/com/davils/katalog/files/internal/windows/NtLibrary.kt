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
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.reinterpret
import platform.windows.GetModuleHandleW
import platform.windows.GetProcAddress
import platform.windows.HINSTANCE__
import platform.windows.LOAD_LIBRARY_SEARCH_SYSTEM32
import platform.windows.LoadLibraryExW

@DavilsPlatformBinding
internal object NtLibrary {
    private val ntdll: CPointer<HINSTANCE__>? = GetModuleHandleW("ntdll.dll")
    private val advapi: CPointer<HINSTANCE__>? =
        LoadLibraryExW("advapi32.dll", null, LOAD_LIBRARY_SEARCH_SYSTEM32.toUInt())

    val createFile: CPointer<
        CFunction<
            (
                COpaquePointer?,
                UInt,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                UInt,
                UInt,
                UInt,
                UInt,
                COpaquePointer?,
                UInt,
            ) -> Int,
            >,
        >? = symbol(ntdll, name = "NtCreateFile")
    val queryInformation: CPointer<CFunction<(COpaquePointer?, COpaquePointer?, COpaquePointer?, UInt, Int) -> Int>>? =
        symbol(ntdll, name = "NtQueryInformationFile")
    val setInformation: CPointer<CFunction<(COpaquePointer?, COpaquePointer?, COpaquePointer?, UInt, Int) -> Int>>? =
        symbol(ntdll, name = "NtSetInformationFile")
    val queryDirectory: CPointer<
        CFunction<
            (
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                UInt,
                Int,
                UByte,
                COpaquePointer?,
                UByte,
            ) -> Int,
            >,
        >? = symbol(ntdll, name = "NtQueryDirectoryFile")
    val closeHandle: CPointer<CFunction<(COpaquePointer?) -> Int>>? = symbol(ntdll, name = "NtClose")
    val readFile: CPointer<
        CFunction<
            (
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                UInt,
                COpaquePointer?,
                COpaquePointer?,
            ) -> Int,
            >,
        >? = symbol(ntdll, name = "NtReadFile")
    val writeFile: CPointer<
        CFunction<
            (
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                UInt,
                COpaquePointer?,
                COpaquePointer?,
            ) -> Int,
            >,
        >? = symbol(ntdll, name = "NtWriteFile")
    val flushFile: CPointer<CFunction<(COpaquePointer?, COpaquePointer?) -> Int>>? =
        symbol(ntdll, name = "NtFlushBuffersFile")
    val lockFile: CPointer<
        CFunction<
            (
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                UInt,
                UByte,
                UByte,
            ) -> Int,
            >,
        >? = symbol(ntdll, name = "NtLockFile")
    val unlockFile: CPointer<
        CFunction<(COpaquePointer?, COpaquePointer?, COpaquePointer?, COpaquePointer?, UInt) -> Int>,
        >? = symbol(ntdll, name = "NtUnlockFile")
    val controlFile: CPointer<
        CFunction<
            (
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                UInt,
                COpaquePointer?,
                UInt,
                COpaquePointer?,
                UInt,
            ) -> Int,
            >,
        >? = symbol(ntdll, name = "NtFsControlFile")
    val statusToError: CPointer<CFunction<(Int) -> UInt>>? = symbol(ntdll, name = "RtlNtStatusToDosError")
    val descriptorFromText: CPointer<
        CFunction<(CPointer<UShortVar>?, UInt, COpaquePointer?, COpaquePointer?) -> Int>,
        >? =
        symbol(advapi, name = "ConvertStringSecurityDescriptorToSecurityDescriptorW")
    val sidToText: CPointer<CFunction<(COpaquePointer?, COpaquePointer?) -> Int>>? =
        symbol(advapi, name = "ConvertSidToStringSidW")
    val securityOf: CPointer<
        CFunction<
            (
                COpaquePointer?,
                Int,
                UInt,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
                COpaquePointer?,
            ) -> UInt,
            >,
        >? = symbol(advapi, name = "GetSecurityInfo")

    private fun <T : CFunction<*>> symbol(module: CPointer<HINSTANCE__>?, name: String): CPointer<T>? =
        module?.let { found -> GetProcAddress(found, name) }?.reinterpret()
}
