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

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.toKString
import platform.posix.EACCES
import platform.posix.EINVAL
import platform.posix.ENOSYS
import platform.posix.EROFS
import platform.posix.F_OK
import platform.posix.O_APPEND
import platform.posix.O_CLOEXEC
import platform.posix.O_CREAT
import platform.posix.O_DIRECTORY
import platform.posix.O_DSYNC
import platform.posix.O_EXCL
import platform.posix.O_NOFOLLOW
import platform.posix.O_RDONLY
import platform.posix.O_RDWR
import platform.posix.O_SYNC
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY
import platform.posix.R_OK
import platform.posix.W_OK
import platform.posix.X_OK
import platform.posix.chmod
import platform.posix.closedir
import platform.posix.dup
import platform.posix.fdopendir
import platform.posix.readdir
import platform.posix.rewinddir
import platform.posix.stat
import platform.posix.syscall
import platform.posix.timespec

private const val CURRENT: String = "."
private const val PARENT: String = ".."
private const val PROCESS_DESCRIPTORS: String = "/proc/self/fd/"

@DavilsPlatformBinding
internal object LinuxEntries : PosixEntries {
    private const val DIRECTORY_FLAGS: Int = O_RDONLY or O_DIRECTORY or O_CLOEXEC
    private const val UTF8_WIDTH: Int = 3

    private val accessModes: Map<AccessMode, Int> = mapOf(
        AccessMode.Read to R_OK,
        AccessMode.Write to W_OK,
        AccessMode.Execute to X_OK,
    )
    private val deniedAccess: Set<Int> = setOf(EACCES, EROFS)

    override fun openDirectory(path: String): Raw<Int> = opened(LinuxCalls.AT_FDCWD, path, DIRECTORY_FLAGS, mode = 0)

    override fun openDirectoryAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<Int> {
        val flags = DIRECTORY_FLAGS or nofollow(isFollowingLinks)
        return opened(directory.toLong(), name, flags, mode = 0)
    }

    override fun openFileAt(directory: Int, name: String, request: OpenRequest, mode: Int): Raw<Int> =
        opened(directory.toLong(), name, flagsOf(request), mode)

    override fun statAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<PosixStat> = memScoped {
        val info = alloc<stat>()
        val flags = LinuxCalls.AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: LinuxCalls.NONE
        LinuxErrors.checked({ syscall(LinuxCalls.NEWFSTATAT, directory.toLong(), name.cstr.ptr, info.ptr, flags) }) {
            LinuxStats.of(info)
        }
    }

    override fun makeDirectoryAt(directory: Int, name: String, mode: Int): Raw<Unit> = memScoped {
        LinuxErrors.checked({ syscall(LinuxCalls.MKDIRAT, directory.toLong(), name.cstr.ptr, mode.toLong()) }) { }
    }

    override fun symbolicLinkAt(target: String, directory: Int, name: String): Raw<Unit> = memScoped {
        LinuxErrors.checked({ syscall(LinuxCalls.SYMLINKAT, target.cstr.ptr, directory.toLong(), name.cstr.ptr) }) { }
    }

    override fun linkAt(sourceDirectory: Int, sourceName: String, directory: Int, name: String): Raw<Unit> = memScoped {
        LinuxErrors.checked({
            syscall(
                LinuxCalls.LINKAT,
                sourceDirectory.toLong(),
                sourceName.cstr.ptr,
                directory.toLong(),
                name.cstr.ptr,
                LinuxCalls.NONE,
            )
        }) { }
    }

    override fun readLinkAt(directory: Int, name: String): Raw<String> = memScoped {
        val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
        val buffer = allocArray<ByteVar>(size)
        val read = LinuxErrors.retried {
            syscall(LinuxCalls.READLINKAT, directory.toLong(), name.cstr.ptr, buffer, size.toLong())
        }
        val failure = linkFailure(
            LinuxErrors.failed(),
        ).takeIf { read < 0 } ?: FileError.NameTooLong.failed().takeIf { read >= size }
        failure ?: Raw.Ok(buffer.readBytes(read.toInt()).decodeToString())
    }

    override fun unlinkAt(directory: Int, name: String, isDirectory: Boolean): Raw<Unit> = memScoped {
        val flags = LinuxCalls.AT_REMOVEDIR.takeIf { isDirectory } ?: LinuxCalls.NONE
        LinuxErrors.checked({ syscall(LinuxCalls.UNLINKAT, directory.toLong(), name.cstr.ptr, flags) }) { }
    }

    override fun renameAt(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean
    ): Raw<Unit> {
        val flags = LinuxCalls.RENAME_NOREPLACE.takeUnless { isReplacing } ?: LinuxCalls.NONE
        val renamed = renamed(directory, name, targetDirectory, targetName, flags)
        val isUnsupported = renamed is Raw.Failed && (renamed.code == EINVAL || renamed.code == ENOSYS) && !isReplacing
        if (!isUnsupported) return renamed
        return checkedRename(directory, name, targetDirectory, targetName)
    }

    override fun names(directory: Int, limit: Int): Raw<List<String>> {
        val copy = dup(directory)
        if (copy < 0) return LinuxErrors.failed()
        return listed(copy, limit)
    }

    private fun listed(copy: Int, limit: Int): Raw<List<String>> {
        val stream = fdopendir(copy)
        if (stream == null) {
            val failure = LinuxErrors.failed()
            platform.posix.close(copy)
            return failure
        }
        try {
            rewinddir(stream)
            val names = ArrayList<String>()
            var entry = readdir(stream)
            while (entry != null && names.size <= limit) {
                val name = entry[0].d_name.toKString()
                if (name != CURRENT && name != PARENT) names.add(name)
                entry = readdir(stream)
            }
            return Raw.Ok(names).takeIf { names.size <= limit } ?: FileError.LimitExceeded.failed()
        } finally {
            closedir(stream)
        }
    }

    override fun accessAt(directory: Int, name: String, mode: AccessMode): Raw<Boolean> {
        val bits = accessModes[mode] ?: F_OK
        val result = memScoped {
            LinuxErrors.retried { syscall(LinuxCalls.FACCESSAT, directory.toLong(), name.cstr.ptr, bits.toLong()) }
        }
        val failure = LinuxErrors.failed()
        val isGranted = result == 0L
        val isDenied = !isGranted && failure.code in deniedAccess
        return Raw.Ok(isGranted).takeIf { isGranted || isDenied } ?: failure
    }

    override fun changeModeAt(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> {
        val flags = LinuxCalls.AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: LinuxCalls.NONE
        val changed = memScoped {
            LinuxErrors.checked({
                syscall(LinuxCalls.FCHMODAT2, directory.toLong(), name.cstr.ptr, mode.toLong(), flags)
            }) { }
        }
        val isMissing = changed is Raw.Failed && changed.code == ENOSYS
        if (!isMissing) return changed
        return changedWithoutFlags(directory, name, mode, isFollowingLinks)
    }

    override fun changeOwnerAt(
        directory: Int,
        name: String,
        user: Int,
        group: Int,
        isFollowingLinks: Boolean
    ): Raw<Unit> = memScoped {
        val flags = LinuxCalls.AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: LinuxCalls.NONE
        LinuxErrors.checked({
            syscall(LinuxCalls.FCHOWNAT, directory.toLong(), name.cstr.ptr, user.toLong(), group.toLong(), flags)
        }) { }
    }

    override fun setTimesAt(directory: Int, name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        memScoped {
            val times = allocArray<timespec>(2)
            LinuxStats.fill(times[0], change.lastAccess)
            LinuxStats.fill(times[1], change.lastModified)
            val flags = LinuxCalls.AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: LinuxCalls.NONE
            LinuxErrors.checked({ syscall(LinuxCalls.UTIMENSAT, directory.toLong(), name.cstr.ptr, times, flags) }) { }
        }

    private fun linkFailure(failure: Raw.Failed): Raw.Failed {
        val isNoLink = failure.code == EINVAL
        return FileError.NotLink.failed(failure.code).takeIf { isNoLink } ?: failure
    }

    private fun opened(directory: Long, name: String, flags: Int, mode: Int): Raw<Int> = memScoped {
        LinuxErrors.checked({ syscall(LinuxCalls.OPENAT, directory, name.cstr.ptr, flags.toLong(), mode.toLong()) }) {
            it.toInt()
        }
    }

    private fun renamed(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        flags: Long
    ): Raw<Unit> = memScoped {
        LinuxErrors.checked({
            syscall(
                LinuxCalls.RENAMEAT2,
                directory.toLong(),
                name.cstr.ptr,
                targetDirectory.toLong(),
                targetName.cstr.ptr,
                flags,
            )
        }) { }
    }

    private fun checkedRename(directory: Int, name: String, targetDirectory: Int, targetName: String): Raw<Unit> {
        val existing = statAt(targetDirectory, targetName, isFollowingLinks = false)
        if (existing is Raw.Ok) return FileError.AlreadyExists.failed()
        return renamed(directory, name, targetDirectory, targetName, LinuxCalls.NONE)
    }

    private fun changedWithoutFlags(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> {
        val flags = O_CLOEXEC or LinuxCalls.O_PATH or nofollow(isFollowingLinks)
        return opened(directory.toLong(), name, flags, mode = 0).then { descriptor ->
            try {
                LinuxIo.stat(descriptor).then { found ->
                    val error = FileError.Unsupported.takeIf { found.type == FileType.SymbolicLink }
                    error?.failed() ?: LinuxErrors.checked(
                        { chmod(PROCESS_DESCRIPTORS + descriptor, mode.convert()).toLong() },
                    ) { }
                }
            } finally {
                LinuxIo.close(descriptor)
            }
        }
    }

    private fun nofollow(isFollowingLinks: Boolean): Int = O_NOFOLLOW.takeUnless { isFollowingLinks } ?: 0

    private fun flagsOf(request: OpenRequest): Int {
        val isReadWrite = request.isReading && request.isWriting
        val access = O_RDWR.takeIf { isReadWrite } ?: O_WRONLY.takeIf { request.isWriting } ?: O_RDONLY
        val options = listOf(
            O_APPEND to request.isAppending,
            O_CREAT to request.isCreating,
            O_EXCL to request.isExclusive,
            O_TRUNC to request.isTruncating,
            O_SYNC to request.isSyncing,
            O_DSYNC to request.isDataSyncing,
            O_NOFOLLOW to !request.isFollowingLinks,
        )
        return options.fold(access or O_CLOEXEC) { flags, [flag, isSet] -> flags or (flag.takeIf { isSet } ?: 0) }
    }
}
