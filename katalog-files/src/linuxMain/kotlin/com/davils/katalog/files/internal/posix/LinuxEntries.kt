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
import platform.posix.EINVAL
import platform.posix.ENOSYS
import platform.posix.EOPNOTSUPP
import platform.posix.EPERM
import platform.posix.EXDEV
import platform.posix.O_CLOEXEC
import platform.posix.O_DIRECTORY
import platform.posix.chmod
import platform.posix.stat
import platform.posix.syscall
import platform.posix.timespec

private const val PROCESS_DESCRIPTORS: String = "/proc/self/fd/"

@DavilsPlatformBinding
internal object LinuxEntries : PosixEntries {
    private const val SEARCH_FLAGS: Int = LinuxCalls.O_PATH or O_DIRECTORY or O_CLOEXEC
    private const val UTF8_WIDTH: Int = 3

    override val renameRefusals: Set<Int> = setOf(EINVAL, ENOSYS)

    override val linkRefusals: Set<Int> = setOf(EPERM, EOPNOTSUPP, EXDEV)

    override fun openDirectory(path: String): Raw<Int> = opened(LinuxCalls.AT_FDCWD, path, DIRECTORY_FLAGS, mode = 0)

    override fun searchDirectory(path: String): Raw<Int> = opened(LinuxCalls.AT_FDCWD, path, SEARCH_FLAGS, mode = 0)

    override fun openDirectoryAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<Int> {
        val flags = DIRECTORY_FLAGS or nofollow(isFollowingLinks)
        return opened(directory.toLong(), name, flags, mode = 0)
    }

    override fun openFileAt(directory: Int, name: String, request: OpenRequest, mode: Int): Raw<Int> =
        opened(directory.toLong(), name, flagsOf(request), mode)

    override fun statAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<PosixStat> = memScoped {
        val info = alloc<stat>()
        val flags = LinuxCalls.AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: LinuxCalls.NONE
        LibcErrors.checked({ syscall(LinuxCalls.NEWFSTATAT, directory.toLong(), name.cstr.ptr, info.ptr, flags) }) {
            LinuxStats.of(info)
        }
    }

    override fun makeDirectoryAt(directory: Int, name: String, mode: Int): Raw<Unit> = memScoped {
        LibcErrors.checked({ syscall(LinuxCalls.MKDIRAT, directory.toLong(), name.cstr.ptr, mode.toLong()) }) { }
    }

    override fun symbolicLinkAt(target: String, directory: Int, name: String): Raw<Unit> = memScoped {
        LibcErrors.checked({ syscall(LinuxCalls.SYMLINKAT, target.cstr.ptr, directory.toLong(), name.cstr.ptr) }) { }
    }

    override fun linkAt(sourceDirectory: Int, sourceName: String, directory: Int, name: String): Raw<Unit> = memScoped {
        LibcErrors.checked({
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
        val read = LibcErrors.retried {
            syscall(LinuxCalls.READLINKAT, directory.toLong(), name.cstr.ptr, buffer, size.toLong())
        }
        linkTargetOf(read, buffer, size)
    }

    override fun unlinkAt(directory: Int, name: String, isDirectory: Boolean): Raw<Unit> = memScoped {
        val flags = LinuxCalls.AT_REMOVEDIR.takeIf { isDirectory } ?: LinuxCalls.NONE
        LibcErrors.checked({ syscall(LinuxCalls.UNLINKAT, directory.toLong(), name.cstr.ptr, flags) }) { }
    }

    override fun renameAt(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean
    ): Raw<Unit> {
        val flags = LinuxCalls.RENAME_NOREPLACE.takeUnless { isReplacing } ?: LinuxCalls.NONE
        return renamed(directory, name, targetDirectory, targetName, flags)
    }

    override fun names(directory: Int, limit: Int): Raw<List<String>> = namesOf(directory, limit)

    override fun accessAt(directory: Int, name: String, mode: AccessMode): Raw<Boolean> {
        val result = memScoped {
            LibcErrors.retried {
                syscall(LinuxCalls.FACCESSAT, directory.toLong(), name.cstr.ptr, accessBits(mode).toLong())
            }
        }
        return accessOf(result)
    }

    override fun changeModeAt(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> {
        val flags = LinuxCalls.AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: LinuxCalls.NONE
        val changed = memScoped {
            LibcErrors.checked({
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
        LibcErrors.checked({
            syscall(LinuxCalls.FCHOWNAT, directory.toLong(), name.cstr.ptr, user.toLong(), group.toLong(), flags)
        }) { }
    }

    override fun setTimesAt(directory: Int, name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        memScoped {
            val times = allocArray<timespec>(2)
            fillTime(times[0], change.lastAccess)
            fillTime(times[1], change.lastModified)
            val flags = LinuxCalls.AT_SYMLINK_NOFOLLOW.takeUnless { isFollowingLinks } ?: LinuxCalls.NONE
            LibcErrors.checked({ syscall(LinuxCalls.UTIMENSAT, directory.toLong(), name.cstr.ptr, times, flags) }) { }
        }

    private fun opened(directory: Long, name: String, flags: Int, mode: Int): Raw<Int> = memScoped {
        LibcErrors.checked({ syscall(LinuxCalls.OPENAT, directory, name.cstr.ptr, flags.toLong(), mode.toLong()) }) {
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
        LibcErrors.checked({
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

    private fun changedWithoutFlags(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> {
        val flags = O_CLOEXEC or LinuxCalls.O_PATH or nofollow(isFollowingLinks)
        return opened(directory.toLong(), name, flags, mode = 0).then { descriptor ->
            try {
                LibcIo.stat(descriptor).then { found ->
                    val error = FileError.Unsupported.takeIf { found.type == FileType.SymbolicLink }
                    error?.failed() ?: LibcErrors.checked(
                        { chmod(PROCESS_DESCRIPTORS + descriptor, mode.convert()).toLong() },
                    ) { }
                }
            } finally {
                LibcIo.close(descriptor)
            }
        }
    }
}
