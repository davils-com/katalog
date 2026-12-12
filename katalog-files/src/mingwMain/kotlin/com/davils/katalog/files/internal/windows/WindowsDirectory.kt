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
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileType
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.windows.CloseHandle
import platform.windows.CreateDirectoryW
import platform.windows.CreateHardLinkW
import platform.windows.CreateSymbolicLinkW
import platform.windows.DeleteFileW
import platform.windows.FILE_WRITE_ATTRIBUTES
import platform.windows.MOVEFILE_REPLACE_EXISTING
import platform.windows.MOVEFILE_WRITE_THROUGH
import platform.windows.MoveFileExW
import platform.windows.RemoveDirectoryW
import platform.windows.SYMBOLIC_LINK_FLAG_ALLOW_UNPRIVILEGED_CREATE
import platform.windows.SYMBOLIC_LINK_FLAG_DIRECTORY
import platform.windows.SetFileAttributesW
import platform.windows.SetFileTime
import platform.windows._FILETIME

@DavilsPlatformBinding
internal class WindowsDirectory(val path: String) : DirectoryHandle {
    override fun attributes(): Raw<FileAttributes> = WindowsInfo.attributes(path, isFollowingLinks = true)

    override fun attributes(name: String, isFollowingLinks: Boolean): Raw<FileAttributes> =
        WindowsInfo.attributes(childOf(name), isFollowingLinks)

    override fun openDirectory(name: String, isFollowingLinks: Boolean): Raw<DirectoryHandle> {
        val child = childOf(name)
        return WindowsInfo.attributes(child, isFollowingLinks).then { found ->
            val isLink = found.type == FileType.SymbolicLink || found.type == FileType.Other
            val error =
                FileError.LinkLoop.takeIf { isLink && !isFollowingLinks }
                    ?: FileError.NotDirectory.takeUnless { found.isDirectory }
            error?.failed() ?: Raw.Ok(WindowsDirectory(child))
        }
    }

    override fun openFile(name: String, request: OpenRequest): Raw<FileHandle> {
        val opened = WindowsEntries.openFile(childOf(name), request)
        return opened.map { handle -> WindowsFile(handle, isWritable = request.isWriting) }
    }

    override fun readSymbolicLink(name: String): Raw<String> = WindowsEntries.readLink(childOf(name))

    override fun names(limit: Int): Raw<List<String>> = WindowsEntries.names(path, limit)

    override fun access(name: String, mode: AccessMode): Raw<Boolean> {
        val child = childOf(name)
        return WindowsEntries.bitsOf(child).then { bits ->
            val isDirectory = WindowsInfo.attributes(child, isFollowingLinks = true).valueOrNull()?.isDirectory == true
            WindowsEntries.access(child, mode, isDirectory, bits)
        }
    }

    override fun setPermissions(name: String, permissions: Set<PosixPermission>, isFollowingLinks: Boolean): Raw<Unit> =
        FileError.Unsupported.failed()

    override fun setTimes(name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        WindowsInfo.opened(childOf(name), FILE_WRITE_ATTRIBUTES.toUInt(), isFollowingLinks).then { handle ->
            try {
                timesSet(handle, change)
            } finally {
                CloseHandle(handle)
            }
        }

    override fun setOwner(name: String, owner: String?, group: String?, isFollowingLinks: Boolean): Raw<Unit> {
        val found = attributes(name, isFollowingLinks)
        val isKept = owner == null && group == null
        if (isKept) return found.map { }
        return found.then { WindowsAccounts.unsupportedChange(owner, group) }
    }

    override fun setDosAttribute(
        name: String,
        attribute: DosAttribute,
        isEnabled: Boolean,
        isFollowingLinks: Boolean
    ): Raw<Unit> {
        val child = childOf(name)
        val bit = WindowsInfo.bitOf(attribute)
        return WindowsEntries.bitsOf(child).then { bits ->
            val set = bits or bit
            val cleared = bits and bit.inv()
            val changed = set.takeIf { isEnabled } ?: cleared
            WindowsErrors.checked(SetFileAttributesW(WindowsPaths.extended(child), changed.toUInt()) != 0) { }
        }
    }

    override fun sync(): Raw<Unit> = FileError.Unsupported.failed()

    override fun close() = Unit

    override fun createDirectory(name: String, permissions: Set<PosixPermission>?): Raw<Unit> =
        WindowsSecurity.ownerOnly(isRequested = permissions != null, isDirectory = true) { security ->
            WindowsErrors.checked(CreateDirectoryW(WindowsPaths.extended(childOf(name)), security) != 0) { }
        }

    override fun createSymbolicLink(name: String, target: String): Raw<Unit> {
        val parsed = FilePath.parseOrNull(target, PathStyle.Windows)
        val resolved = target.takeIf { parsed?.isAbsolute == true } ?: childOf(target)
        val isDirectory = WindowsInfo.attributes(resolved, isFollowingLinks = true).valueOrNull()?.isDirectory == true
        val directory = SYMBOLIC_LINK_FLAG_DIRECTORY.takeIf { isDirectory } ?: 0
        val flags = (SYMBOLIC_LINK_FLAG_ALLOW_UNPRIVILEGED_CREATE or directory).toUInt()
        val isCreated = CreateSymbolicLinkW(WindowsPaths.extended(childOf(name)), target, flags).toInt() != 0
        return WindowsErrors.checked(isCreated) { }
    }

    override fun createLink(name: String, source: DirectoryHandle, sourceName: String): Raw<Unit> {
        val existing = WindowsPaths.extended((source as WindowsDirectory).childOf(sourceName))
        return WindowsErrors.checked(CreateHardLinkW(WindowsPaths.extended(childOf(name)), existing, null) != 0) { }
    }

    override fun delete(name: String, isDirectory: Boolean): Raw<Unit> {
        val child = childOf(name)
        val isRemoved = isDirectory || WindowsEntries.isDirectoryLink(child)
        val target = WindowsPaths.extended(child)
        val isDone = when (isRemoved) {
            true -> RemoveDirectoryW(target) != 0
            false -> DeleteFileW(target) != 0
        }
        return WindowsErrors.checked(isDone) { }
    }

    override fun rename(name: String, target: DirectoryHandle, targetName: String, isReplacing: Boolean): Raw<Unit> {
        val destination = WindowsPaths.extended((target as WindowsDirectory).childOf(targetName))
        val replacing = MOVEFILE_REPLACE_EXISTING.takeIf { isReplacing } ?: 0
        val flags = (MOVEFILE_WRITE_THROUGH or replacing).toUInt()
        return WindowsErrors.checked(MoveFileExW(WindowsPaths.extended(childOf(name)), destination, flags) != 0) { }
    }

    fun childOf(name: String): String = WindowsPaths.child(path, name)

    private fun timesSet(handle: Handle, change: TimesChange): Raw<Unit> = memScoped {
        val creation = change.creation?.let { time -> alloc<_FILETIME>().also { WindowsTimes.fill(it, time) } }
        val access = change.lastAccess?.let { time -> alloc<_FILETIME>().also { WindowsTimes.fill(it, time) } }
        val write = change.lastModified?.let { time -> alloc<_FILETIME>().also { WindowsTimes.fill(it, time) } }
        WindowsErrors.checked(SetFileTime(handle, creation?.ptr, access?.ptr, write?.ptr) != 0) { }
    }
}
