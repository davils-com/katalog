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

@file:OptIn(ExperimentalForeignApi::class)

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import platform.osx.MNT_RDONLY
import platform.osx.statfs
import platform.posix.F_FULLFSYNC
import platform.posix.UTIME_OMIT
import platform.posix._CS_DARWIN_USER_TEMP_DIR
import platform.posix.confstr
import platform.posix.fchmod
import platform.posix.fcntl
import platform.posix.fstat
import platform.posix.fsync
import platform.posix.stat

private const val UTF8_WIDTH: Int = 3

internal actual fun statOf(descriptor: Int): Raw<PosixStat> = memScoped {
    val info = alloc<stat>()
    LibcErrors.checked({ fstat(descriptor, info.ptr).toLong() }) { MacosStats.of(info) }
}

internal actual fun changedMode(descriptor: Int, mode: Int): Raw<Unit> =
    LibcErrors.checked({ fchmod(descriptor, mode.convert()).toLong() }) { }

internal actual fun synced(descriptor: Int, isMetadata: Boolean): Raw<Unit> {
    val full = LibcErrors.retried { fcntl(descriptor, F_FULLFSYNC).toLong() }
    val isFlushed = full == 0L
    if (isFlushed) return done
    return LibcErrors.checked({ fsync(descriptor).toLong() }) { }
}

internal actual fun descriptionLockCommand(): Int = MacosCalls.F_OFD_SETLK

internal actual fun omittedTime(): Long = UTIME_OMIT.toLong()

internal actual fun systemTemporaryDirectory(): String? = memScoped {
    val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
    val buffer = allocArray<ByteVar>(size)
    val length = confstr(_CS_DARWIN_USER_TEMP_DIR, buffer, size.convert()).toInt()
    val isUsable = length in 2..size
    val text = buffer.toKString()
    text.trimEnd('/').takeIf { isUsable }
}

internal actual fun storeOf(path: String): Raw<FileStore> = memScoped {
    val info = alloc<statfs>()
    LibcErrors.checked({ statfs(path, info.ptr).toLong() }) {
        val unit = info.f_bsize.toLong()
        FileStore(
            name = info.f_mntfromname.toKString(),
            type = info.f_fstypename.toKString(),
            isReadOnly = info.f_flags.toInt() and MNT_RDONLY != 0,
            totalSpace = info.f_blocks.toLong() * unit,
            usableSpace = info.f_bavail.toLong() * unit,
            unallocatedSpace = info.f_bfree.toLong() * unit,
        )
    }
}

internal actual fun isWatchNative(): Boolean = false

internal actual fun watched(path: String, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
    FileError.Unsupported.failed()
