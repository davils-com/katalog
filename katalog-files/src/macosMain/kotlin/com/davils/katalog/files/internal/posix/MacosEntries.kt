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

import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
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
import platform.posix.AT_FDCWD
import platform.posix.AT_REMOVEDIR
import platform.posix.AT_SYMLINK_NOFOLLOW
import platform.posix.ENOTSUP
import platform.posix.EOPNOTSUPP
import platform.posix.EPERM
import platform.posix.EXDEV
import platform.posix.O_CLOEXEC
import platform.posix.O_DIRECTORY
import platform.posix.faccessat
import platform.posix.fchmodat
import platform.posix.fchownat
import platform.posix.fstatat
import platform.posix.linkat
import platform.posix.mkdirat
import platform.posix.readlinkat
import platform.posix.renameatx_np
import platform.posix.stat
import platform.posix.symlinkat
import platform.posix.syscall
import platform.posix.timespec
import platform.posix.unlinkat
import platform.posix.utimensat

@DavilsPlatformBinding
internal object MacosEntries : PosixEntries {
    private const val SEARCH_FLAGS: Int = MacosCalls.O_SEARCH or O_DIRECTORY or O_CLOEXEC
    private const val UTF8_WIDTH: Int = 3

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
        LibcErrors.checked({ fstatat(directory, name, info.ptr, flags).toLong() }) { MacosStats.of(info) }
    }

    override fun makeDirectoryAt(directory: Int, name: String, mode: Int): Raw<Unit> =
        LibcErrors.checked({ mkdirat(directory, name, mode.convert()).toLong() }) { }

    override fun symbolicLinkAt(target: String, directory: Int, name: String): Raw<Unit> =
        LibcErrors.checked({ symlinkat(target, directory, name).toLong() }) { }

    override fun linkAt(sourceDirectory: Int, sourceName: String, directory: Int, name: String): Raw<Unit> =
        LibcErrors.checked({ linkat(sourceDirectory, sourceName, directory, name, MacosCalls.NONE).toLong() }) { }

    override fun readLinkAt(directory: Int, name: String): Raw<String> = memScoped {
        val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
        val buffer = allocArray<ByteVar>(size)
        val read = LibcErrors.retried { readlinkat(directory, name, buffer, size.convert()) }
        linkTargetOf(read, buffer, size)
    }

    override fun unlinkAt(directory: Int, name: String, isDirectory: Boolean): Raw<Unit> {
        val flags = AT_REMOVEDIR.takeIf { isDirectory } ?: MacosCalls.NONE
        return LibcErrors.checked({ unlinkat(directory, name, flags).toLong() }) { }
    }

    override fun renameAt(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean
    ): Raw<Unit> {
        val flags = MacosCalls.RENAME_EXCL.takeUnless { isReplacing } ?: 0u
        return LibcErrors.checked({ renameatx_np(directory, name, targetDirectory, targetName, flags).toLong() }) { }
    }

    override fun names(directory: Int, limit: Int): Raw<List<String>> = namesOf(directory, limit)

    override fun accessAt(directory: Int, name: String, mode: AccessMode): Raw<Boolean> {
        val result = LibcErrors.retried { faccessat(directory, name, accessBits(mode), MacosCalls.NONE).toLong() }
        return accessOf(result)
    }

    override fun changeModeAt(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> {
        val flags = linkFlags(isFollowingLinks)
        return LibcErrors.checked({ fchmodat(directory, name, mode.convert(), flags).toLong() }) { }
    }

    override fun changeOwnerAt(
        directory: Int,
        name: String,
        user: Int,
        group: Int,
        isFollowingLinks: Boolean
    ): Raw<Unit> {
        val flags = linkFlags(isFollowingLinks)
        return LibcErrors.checked({ fchownat(directory, name, user.convert(), group.convert(), flags).toLong() }) { }
    }

    override fun setTimesAt(directory: Int, name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        memScoped {
            val times = allocArray<timespec>(2)
            fillTime(times[0], change.lastAccess)
            fillTime(times[1], change.lastModified)
            val flags = linkFlags(isFollowingLinks)
            LibcErrors.checked({ utimensat(directory, name, times, flags).toLong() }) { }
        }

    private fun opened(directory: Int, name: String, flags: Int, mode: Int): Raw<Int> = memScoped {
        LibcErrors.checked({
            syscall(MacosCalls.OPENAT, directory.toLong(), name.cstr.ptr, flags.toLong(), mode.toLong()).toLong()
        }) { it.toInt() }
    }

    private fun linkFlags(isFollowingLinks: Boolean): Int =
        AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: MacosCalls.NONE
}
