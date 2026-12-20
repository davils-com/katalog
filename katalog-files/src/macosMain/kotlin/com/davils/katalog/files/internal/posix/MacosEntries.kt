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
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.failed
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
import platform.posix.AT_FDCWD
import platform.posix.AT_REMOVEDIR
import platform.posix.AT_SYMLINK_NOFOLLOW
import platform.posix.EINVAL
import platform.posix.ENOTSUP
import platform.posix.EOPNOTSUPP
import platform.posix.EPERM
import platform.posix.EXDEV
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
import platform.posix.closedir
import platform.posix.dup
import platform.posix.faccessat
import platform.posix.fchmodat
import platform.posix.fchownat
import platform.posix.fdopendir
import platform.posix.fstatat
import platform.posix.linkat
import platform.posix.mkdirat
import platform.posix.readdir
import platform.posix.readlinkat
import platform.posix.renameatx_np
import platform.posix.rewinddir
import platform.posix.stat
import platform.posix.symlinkat
import platform.posix.syscall
import platform.posix.timespec
import platform.posix.unlinkat
import platform.posix.utimensat

private const val CURRENT: String = "."
private const val PARENT: String = ".."

@DavilsPlatformBinding
internal object MacosEntries : PosixEntries {
    private const val DIRECTORY_FLAGS: Int = O_RDONLY or O_DIRECTORY or O_CLOEXEC
    private const val SEARCH_FLAGS: Int = MacosCalls.O_SEARCH or O_DIRECTORY or O_CLOEXEC
    private const val UTF8_WIDTH: Int = 3

    private val accessModes: Map<AccessMode, Int> = mapOf(
        AccessMode.Read to R_OK,
        AccessMode.Write to W_OK,
        AccessMode.Execute to X_OK,
    )

    private val deniedAccess: Set<FileError> = setOf(FileError.AccessDenied, FileError.ReadOnlyStore)

    override val renameRefusals: Set<Int> = emptySet()

    override val linkRefusals: Set<Int> = setOf(EPERM, ENOTSUP, EOPNOTSUPP, EXDEV)

    override fun openDirectory(path: String): Raw<Int> = opened(AT_FDCWD, path, DIRECTORY_FLAGS, mode = 0)

    override fun searchDirectory(path: String): Raw<Int> = opened(AT_FDCWD, path, SEARCH_FLAGS, mode = 0)

    override fun openDirectoryAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<Int> {
        val flags = DIRECTORY_FLAGS or nofollow(isFollowingLinks)
        return opened(directory, name, flags, mode = 0)
    }

    override fun openFileAt(directory: Int, name: String, request: OpenRequest, mode: Int): Raw<Int> =
        opened(directory, name, flagsOf(request), mode)

    override fun statAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<PosixStat> = memScoped {
        val info = alloc<stat>()
        val flags = linkFlags(isFollowingLinks)
        MacosErrors.checked({ fstatat(directory, name, info.ptr, flags).toLong() }) { MacosStats.of(info) }
    }

    override fun makeDirectoryAt(directory: Int, name: String, mode: Int): Raw<Unit> =
        MacosErrors.checked({ mkdirat(directory, name, mode.convert()).toLong() }) { }

    override fun symbolicLinkAt(target: String, directory: Int, name: String): Raw<Unit> =
        MacosErrors.checked({ symlinkat(target, directory, name).toLong() }) { }

    override fun linkAt(sourceDirectory: Int, sourceName: String, directory: Int, name: String): Raw<Unit> =
        MacosErrors.checked({ linkat(sourceDirectory, sourceName, directory, name, MacosCalls.NONE).toLong() }) { }

    override fun readLinkAt(directory: Int, name: String): Raw<String> = memScoped {
        val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
        val buffer = allocArray<ByteVar>(size)
        val read = MacosErrors.retried { readlinkat(directory, name, buffer, size.convert()) }
        val failure = linkFailure(
            MacosErrors.failed(),
        ).takeIf { read < 0 } ?: FileError.NameTooLong.failed().takeIf { read >= size }
        failure ?: Raw.Ok(buffer.readBytes(read.toInt()).decodeToString())
    }

    override fun unlinkAt(directory: Int, name: String, isDirectory: Boolean): Raw<Unit> {
        val flags = AT_REMOVEDIR.takeIf { isDirectory } ?: MacosCalls.NONE
        return MacosErrors.checked({ unlinkat(directory, name, flags).toLong() }) { }
    }

    override fun renameAt(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean
    ): Raw<Unit> {
        val flags = MacosCalls.RENAME_EXCL.takeUnless { isReplacing } ?: 0u
        return MacosErrors.checked({ renameatx_np(directory, name, targetDirectory, targetName, flags).toLong() }) { }
    }

    override fun names(directory: Int, limit: Int): Raw<List<String>> {
        val copy = dup(directory)
        if (copy < 0) return MacosErrors.failed()
        return listed(copy, limit)
    }

    private fun listed(copy: Int, limit: Int): Raw<List<String>> {
        val stream = fdopendir(copy)
        if (stream == null) {
            val failure = MacosErrors.failed()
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
        val result = MacosErrors.retried { faccessat(directory, name, bits, MacosCalls.NONE).toLong() }
        val failure = MacosErrors.failed()
        val isGranted = result == 0L
        val isDenied = !isGranted && failure.error in deniedAccess
        return Raw.Ok(isGranted).takeIf { isGranted || isDenied } ?: failure
    }

    override fun changeModeAt(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> {
        val flags = linkFlags(isFollowingLinks)
        return MacosErrors.checked({ fchmodat(directory, name, mode.convert(), flags).toLong() }) { }
    }

    override fun changeOwnerAt(
        directory: Int,
        name: String,
        user: Int,
        group: Int,
        isFollowingLinks: Boolean
    ): Raw<Unit> {
        val flags = linkFlags(isFollowingLinks)
        return MacosErrors.checked({ fchownat(directory, name, user.convert(), group.convert(), flags).toLong() }) { }
    }

    override fun setTimesAt(directory: Int, name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        memScoped {
            val times = allocArray<timespec>(2)
            MacosStats.fill(times[0], change.lastAccess)
            MacosStats.fill(times[1], change.lastModified)
            val flags = linkFlags(isFollowingLinks)
            MacosErrors.checked({ utimensat(directory, name, times, flags).toLong() }) { }
        }

    private fun linkFailure(failure: Raw.Failed): Raw.Failed {
        val isNoLink = failure.code == EINVAL
        return FileError.NotLink.failed(failure.code).takeIf { isNoLink } ?: failure
    }

    private fun opened(directory: Int, name: String, flags: Int, mode: Int): Raw<Int> = memScoped {
        MacosErrors.checked({
            syscall(MacosCalls.OPENAT, directory.toLong(), name.cstr.ptr, flags.toLong(), mode.toLong()).toLong()
        }) { it.toInt() }
    }

    private fun linkFlags(isFollowingLinks: Boolean): Int =
        AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: MacosCalls.NONE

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
