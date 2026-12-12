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
import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.FilesBackend
import com.davils.katalog.files.FilesCapabilities
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.disk.PolledWatch
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKStringFromUtf16
import kotlinx.cinterop.value
import platform.windows.CloseHandle
import platform.windows.FILE_NAME_NORMALIZED
import platform.windows.FILE_READ_ATTRIBUTES
import platform.windows.FILE_READ_ONLY_VOLUME
import platform.windows.GetCurrentDirectoryW
import platform.windows.GetDiskFreeSpaceExW
import platform.windows.GetFinalPathNameByHandleW
import platform.windows.GetLogicalDrives
import platform.windows.GetTempPathW
import platform.windows.GetVolumeInformationW
import platform.windows.GetVolumePathNameW
import platform.windows.Sleep
import platform.windows.VOLUME_NAME_DOS
import platform.windows._ULARGE_INTEGER

private const val DRIVE_COUNT: Int = 26
private const val VOLUME_TEXT: Int = 261
private const val UTF16_UNITS: Int = 2
private const val SEPARATOR: Char = '\\'

@DavilsPlatformBinding
internal object WindowsBackend : FileBackend {
    override val style: PathStyle = PathStyle.Windows

    override val capabilities: FilesCapabilities = FilesCapabilities(
        backend = FilesBackend.Windows,
        isConfined = false,
        hasPosixAttributes = false,
        hasDosAttributes = true,
        isNativeWatch = false,
    )

    private val pathUnits: Int = FileLimits.MAX_PATH_LENGTH * UTF16_UNITS

    override fun openDirectory(path: FilePath): Raw<DirectoryHandle> {
        val text = path.toString()
        return WindowsInfo.attributes(text, isFollowingLinks = true).then { found ->
            FileError.NotDirectory.failed().takeUnless { found.isDirectory } ?: Raw.Ok(WindowsDirectory(text))
        }
    }

    override fun absolute(path: FilePath): Raw<FilePath> = currentDirectory().map { current -> current.resolve(path) }

    override fun realPath(path: FilePath): Raw<FilePath> =
        WindowsInfo.opened(path.toString(), FILE_READ_ATTRIBUTES.toUInt(), isFollowingLinks = true).then { handle ->
            try {
                memScoped {
                    val buffer = allocArray<UShortVar>(pathUnits)
                    val flags = (FILE_NAME_NORMALIZED or VOLUME_NAME_DOS).toUInt()
                    val length = GetFinalPathNameByHandleW(handle, buffer, pathUnits.toUInt(), flags).toInt()
                    WindowsErrors
                        .checked(
                            length in 1 until pathUnits,
                        ) { buffer.toKStringFromUtf16() }
                        .then(WindowsPaths::parsed)
                }
            } finally {
                CloseHandle(handle)
            }
        }

    override fun temporaryDirectory(): Raw<FilePath> = memScoped {
        val buffer = allocArray<UShortVar>(pathUnits)
        val length = GetTempPathW(pathUnits.toUInt(), buffer).toInt()
        WindowsErrors
            .checked(
                length in 1 until pathUnits,
            ) { rootKept(buffer.toKStringFromUtf16()) }
            .then(WindowsPaths::parsed)
    }

    override fun store(path: FilePath): Raw<FileStore> = memScoped {
        val root = allocArray<UShortVar>(pathUnits)
        val isFound = GetVolumePathNameW(WindowsPaths.extended(path.toString()), root, pathUnits.toUInt()) != 0
        WindowsErrors.checked(isFound) { root.toKStringFromUtf16() }.then(::storeAt)
    }

    override fun roots(): Raw<List<FilePath>> {
        val drives = GetLogicalDrives().toInt()
        val letters = (0 until DRIVE_COUNT).filter { index -> drives and (1 shl index) != 0 }
        val roots = letters.mapNotNull { index -> FilePath.parseOrNull("${'A' + index}:$SEPARATOR", PathStyle.Windows) }
        return WindowsErrors.checked(drives != 0) { roots }
    }

    override fun watch(path: FilePath, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
        PolledWatch.opened(
            backend = this,
            path = path,
            isRecursive = isRecursive,
            limits = limits,
        ) { millis -> Sleep(millis.toUInt()) }

    private fun currentDirectory(): Raw<FilePath> = memScoped {
        val buffer = allocArray<UShortVar>(pathUnits)
        val length = GetCurrentDirectoryW(pathUnits.toUInt(), buffer).toInt()
        WindowsErrors.checked(length in 1 until pathUnits) { buffer.toKStringFromUtf16() }.then(WindowsPaths::parsed)
    }

    private fun storeAt(root: String): Raw<FileStore> = memScoped {
        val available = alloc<_ULARGE_INTEGER>()
        val total = alloc<_ULARGE_INTEGER>()
        val free = alloc<_ULARGE_INTEGER>()
        val name = allocArray<UShortVar>(VOLUME_TEXT)
        val type = allocArray<UShortVar>(VOLUME_TEXT)
        val flags = alloc<UIntVar>()
        val isMeasured = GetDiskFreeSpaceExW(root, available.ptr, total.ptr, free.ptr) != 0
        val isDescribed = isMeasured &&
            GetVolumeInformationW(
                root,
                name,
                VOLUME_TEXT.toUInt(),
                null,
                null,
                flags.ptr,
                type,
                VOLUME_TEXT.toUInt(),
            ) != 0
        WindowsErrors.checked(isDescribed) {
            FileStore(
                name = name.toKStringFromUtf16(),
                type = type.toKStringFromUtf16(),
                isReadOnly = flags.value.toInt() and FILE_READ_ONLY_VOLUME != 0,
                totalSpace = total.QuadPart.toLong(),
                usableSpace = available.QuadPart.toLong(),
                unallocatedSpace = free.QuadPart.toLong(),
            )
        }
    }

    private fun rootKept(text: String): String {
        val trimmed = text.trimEnd(SEPARATOR)
        val isDrive = trimmed.length == 2 && trimmed.endsWith(':')
        return text.takeIf { isDrive } ?: trimmed
    }
}
