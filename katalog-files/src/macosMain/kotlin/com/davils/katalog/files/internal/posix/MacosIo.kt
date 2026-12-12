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
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import platform.posix.EACCES
import platform.posix.EAGAIN
import platform.posix.EBADF
import platform.posix.EINVAL
import platform.posix.F_FULLFSYNC
import platform.posix.F_RDLCK
import platform.posix.F_SETLK
import platform.posix.F_UNLCK
import platform.posix.F_WRLCK
import platform.posix.SEEK_SET
import platform.posix.errno
import platform.posix.fchmod
import platform.posix.fcntl
import platform.posix.flock
import platform.posix.fstat
import platform.posix.fsync
import platform.posix.ftruncate
import platform.posix.pread
import platform.posix.pwrite
import platform.posix.stat
import platform.posix.write

@DavilsPlatformBinding
internal object MacosIo : PosixIo {
    private const val END: Int = -1

    private val busy: Set<Int> = setOf(EAGAIN, EACCES)

    override fun stat(descriptor: Int): Raw<PosixStat> = memScoped {
        val info = alloc<stat>()
        MacosErrors.checked({ fstat(descriptor, info.ptr).toLong() }) { MacosStats.of(info) }
    }

    override fun read(descriptor: Int, position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (length == 0) return Raw.Ok(0)
        val read = target.usePinned { pinned ->
            MacosErrors.retried { pread(descriptor, pinned.addressOf(offset), length.convert(), position) }
        }
        return when (read < 0) {
            true -> MacosErrors.failed()
            false -> Raw.Ok(read.toInt().takeIf { read > 0 } ?: END)
        }
    }

    override fun write(descriptor: Int, position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (length == 0) return Raw.Ok(0)
        return source.usePinned { pinned ->
            MacosErrors.checked(
                { pwrite(descriptor, pinned.addressOf(offset), length.convert(), position) },
            ) { it.toInt() }
        }
    }

    override fun append(descriptor: Int, source: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (length == 0) return Raw.Ok(0)
        return source.usePinned { pinned ->
            MacosErrors.checked({ write(descriptor, pinned.addressOf(offset), length.convert()) }) { it.toInt() }
        }
    }

    override fun truncate(descriptor: Int, size: Long): Raw<Unit> = stat(descriptor).then { found ->
        shrunk(descriptor, size, found.size)
    }

    override fun changeMode(descriptor: Int, mode: Int): Raw<Unit> =
        MacosErrors.checked({ fchmod(descriptor, mode.convert()).toLong() }) { }

    override fun sync(descriptor: Int, isMetadata: Boolean): Raw<Unit> {
        val full = MacosErrors.retried { fcntl(descriptor, F_FULLFSYNC).toLong() }
        val isFlushed = full == 0L
        if (isFlushed) return done
        return MacosErrors.checked({ fsync(descriptor).toLong() }) { }
    }

    override fun tryLock(descriptor: Int, position: Long, size: Long, isShared: Boolean): Raw<Boolean> {
        val type = F_RDLCK.takeIf { isShared } ?: F_WRLCK
        val result = locked(descriptor, MacosCalls.F_OFD_SETLK, type, position, size)
        val code = errno
        val isOld = result < 0 && code == EINVAL
        val outcome = locked(descriptor, F_SETLK, type, position, size).takeIf { isOld } ?: result
        val failure = errno
        val isBusy = outcome < 0 && failure in busy
        val denied = FileError.AccessDenied.failed(failure).takeIf { failure == EBADF }
        return Raw.Ok(outcome == 0).takeIf { outcome == 0 || isBusy } ?: denied ?: MacosErrors.failed(failure)
    }

    override fun unlock(descriptor: Int, position: Long, size: Long): Raw<Unit> {
        val result = locked(descriptor, MacosCalls.F_OFD_SETLK, F_UNLCK, position, size)
        val isOld = result < 0 && errno == EINVAL
        val outcome = locked(descriptor, F_SETLK, F_UNLCK, position, size).takeIf { isOld } ?: result
        return done.takeIf { outcome == 0 } ?: MacosErrors.failed()
    }

    override fun close(descriptor: Int) {
        val _ = platform.posix.close(descriptor)
    }

    private fun shrunk(descriptor: Int, size: Long, current: Long): Raw<Unit> {
        if (size >= current) return done
        return MacosErrors.checked({ ftruncate(descriptor, size).toLong() }) { }
    }

    private fun locked(descriptor: Int, command: Int, type: Int, position: Long, size: Long): Int = memScoped {
        val request = alloc<flock>()
        request.l_type = type.convert()
        request.l_whence = SEEK_SET.convert()
        request.l_start = position
        request.l_len = size.takeUnless { size == Long.MAX_VALUE } ?: 0
        request.l_pid = 0
        fcntl(descriptor, command, request.ptr)
    }
}
