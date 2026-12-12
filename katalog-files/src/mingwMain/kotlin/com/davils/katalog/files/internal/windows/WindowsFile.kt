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

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.LockHandle
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValue
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.windows.CloseHandle
import platform.windows.ERROR_HANDLE_EOF
import platform.windows.ERROR_IO_PENDING
import platform.windows.ERROR_LOCK_VIOLATION
import platform.windows.FILE_BEGIN
import platform.windows.FlushFileBuffers
import platform.windows.GetFileSizeEx
import platform.windows.LOCKFILE_EXCLUSIVE_LOCK
import platform.windows.LOCKFILE_FAIL_IMMEDIATELY
import platform.windows.LockFileEx
import platform.windows.ReadFile
import platform.windows.SetEndOfFile
import platform.windows.SetFilePointerEx
import platform.windows.UnlockFileEx
import platform.windows.WriteFile
import platform.windows._LARGE_INTEGER
import platform.windows._OVERLAPPED

private const val END: Int = -1
private const val LOW_MASK: Long = 0xFFFF_FFFF
private const val AT_END: UInt = 0xFFFF_FFFFu

@DavilsPlatformBinding
internal class WindowsFile(private val handle: Handle, private val isWritable: Boolean) : FileHandle {
    private val busy: Set<Int> = setOf(ERROR_LOCK_VIOLATION, ERROR_IO_PENDING)

    override fun read(position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (length == 0) return Raw.Ok(0)
        return memScoped {
            val overlapped = overlappedAt(position)
            val count = alloc<UIntVar>()
            val isRead = target.usePinned { pinned ->
                ReadFile(handle, pinned.addressOf(offset), length.toUInt(), count.ptr, overlapped.ptr) != 0
            }
            val code = WindowsErrors.code()
            val isEnd = !isRead && code == ERROR_HANDLE_EOF
            val read = count.value.toInt()
            val isEmpty = isRead && read == 0
            Raw.Ok(END).takeIf { isEnd || isEmpty } ?: WindowsErrors.checked(isRead) { read }
        }
    }

    override fun write(position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> =
        written(source, offset, length) { overlapped -> place(overlapped, position) }

    override fun append(source: ByteArray, offset: Int, length: Int): Raw<Int> =
        written(source, offset, length) { overlapped ->
            overlapped.Offset = AT_END
            overlapped.OffsetHigh = AT_END
        }

    override fun size(): Raw<Long> = memScoped {
        val size = alloc<_LARGE_INTEGER>()
        WindowsErrors.checked(GetFileSizeEx(handle, size.ptr) != 0) { size.QuadPart }
    }

    override fun truncate(size: Long): Raw<Unit> = size().then { current -> shrunk(size, current) }

    override fun sync(isMetadata: Boolean): Raw<Unit> = WindowsErrors.checked(FlushFileBuffers(handle) != 0) { }

    override fun attributes(): Raw<FileAttributes> = WindowsInfo.attributesOf(handle)

    override fun tryLock(position: Long, size: Long, isShared: Boolean): Raw<LockHandle?> {
        val isRefused = !isShared && !isWritable
        if (isRefused) return FileError.AccessDenied.failed()
        val exclusive = LOCKFILE_EXCLUSIVE_LOCK.takeUnless { isShared } ?: 0
        val flags = (LOCKFILE_FAIL_IMMEDIATELY or exclusive).toUInt()
        val isTaken = memScoped {
            val overlapped = overlappedAt(position)
            LockFileEx(handle, flags, 0u, low(size), high(size), overlapped.ptr) != 0
        }
        val code = WindowsErrors.code()
        val isBusy = !isTaken && code in busy
        val taken = WindowsErrors.checked<LockHandle?>(isTaken) { LockHandle { unlocked(position, size) } }
        return Raw.Ok(null).takeIf { isBusy } ?: taken
    }

    override fun close() {
        CloseHandle(handle)
    }

    private fun shrunk(size: Long, current: Long): Raw<Unit> {
        if (size >= current) return done
        val distance = cValue<_LARGE_INTEGER> { QuadPart = size }
        val isMoved = SetFilePointerEx(handle, distance, null, FILE_BEGIN.toUInt()) != 0
        return WindowsErrors.checked(isMoved && SetEndOfFile(handle) != 0) { }
    }

    private fun unlocked(position: Long, size: Long): Raw<Unit> = memScoped {
        val overlapped = overlappedAt(position)
        WindowsErrors.checked(UnlockFileEx(handle, 0u, low(size), high(size), overlapped.ptr) != 0) { }
    }

    private inline fun written(source: ByteArray, offset: Int, length: Int, position: (_OVERLAPPED) -> Unit): Raw<Int> {
        if (length == 0) return Raw.Ok(0)
        return memScoped {
            val overlapped = alloc<_OVERLAPPED>()
            position(overlapped)
            val count = alloc<UIntVar>()
            val isWritten = source.usePinned { pinned ->
                WriteFile(handle, pinned.addressOf(offset), length.toUInt(), count.ptr, overlapped.ptr) != 0
            }
            WindowsErrors.checked(isWritten) { count.value.toInt() }
        }
    }

    private fun MemScope.overlappedAt(position: Long): _OVERLAPPED {
        val overlapped = alloc<_OVERLAPPED>()
        place(overlapped, position)
        return overlapped
    }

    private fun place(overlapped: _OVERLAPPED, position: Long) {
        overlapped.Offset = low(position)
        overlapped.OffsetHigh = high(position)
    }

    private fun low(value: Long): UInt = (value and LOW_MASK).toUInt()

    private fun high(value: Long): UInt = (value ushr Int.SIZE_BITS).toUInt()
}
