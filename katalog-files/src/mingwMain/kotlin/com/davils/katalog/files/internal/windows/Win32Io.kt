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
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.windows.ERROR_HANDLE_EOF
import platform.windows.FlushFileBuffers
import platform.windows.LOCKFILE_EXCLUSIVE_LOCK
import platform.windows.LOCKFILE_FAIL_IMMEDIATELY
import platform.windows.LockFileEx
import platform.windows.ReadFile
import platform.windows.SetFileInformationByHandle
import platform.windows.UnlockFileEx
import platform.windows.WriteFile
import platform.windows._FILE_INFO_BY_HANDLE_CLASS
import platform.windows._OVERLAPPED

@DavilsPlatformBinding
internal object Win32Io : NtIoApi {
    private const val LOW_MASK: Long = 0xFFFF_FFFF
    private const val APPEND: Long = -1
    private const val AT_END: UInt = 0xFFFF_FFFFu

    override fun read(handle: Long, position: Long, target: ByteArray, offset: Int, length: Int): Long {
        val isRefused = position < 0 || !isInside(target, offset, length)
        if (isRefused) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val overlapped = alloc<_OVERLAPPED>()
            placed(overlapped, position)
            val count = alloc<UIntVar>()
            val outcome = target.usePinned { pinned ->
                val start = pinned.addressOf(offset)
                val file = Win32Results.handleOf(handle)
                val isRead = ReadFile(file, start, length.toUInt(), count.ptr, overlapped.ptr)
                Win32Results.checked(isDone = isRead != 0, value = count.value.toLong())
            }
            val isEnd = outcome == -ERROR_HANDLE_EOF.toLong()
            count.value.toLong().takeIf { isEnd } ?: outcome
        }
    }

    override fun write(handle: Long, position: Long, source: ByteArray, offset: Int, length: Int): Long {
        val isRefused = position < APPEND || !isInside(source, offset, length)
        if (isRefused) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val overlapped = alloc<_OVERLAPPED>()
            placed(overlapped, position)
            val count = alloc<UIntVar>()
            source.usePinned { pinned ->
                val start = pinned.addressOf(offset)
                val file = Win32Results.handleOf(handle)
                val isWritten = WriteFile(file, start, length.toUInt(), count.ptr, overlapped.ptr)
                Win32Results.checked(isDone = isWritten != 0, value = count.value.toLong())
            }
        }
    }

    override fun flush(handle: Long): Long = Win32Results.checked(FlushFileBuffers(Win32Results.handleOf(handle)) != 0)

    override fun truncate(handle: Long, size: Long): Long {
        if (size < 0) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val end = alloc<LongVar>()
            end.value = size
            val isSet = SetFileInformationByHandle(
                Win32Results.handleOf(handle),
                _FILE_INFO_BY_HANDLE_CLASS.FileEndOfFileInfo,
                end.ptr,
                Long.SIZE_BYTES.toUInt(),
            ) != 0
            Win32Results.checked(isSet)
        }
    }

    override fun lock(handle: Long, position: Long, size: Long, isExclusive: Boolean): Long {
        if (position < 0 || size < 0) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val overlapped = alloc<_OVERLAPPED>()
            placed(overlapped, position)
            val exclusive = LOCKFILE_EXCLUSIVE_LOCK.takeIf { isExclusive } ?: 0
            val flags = (LOCKFILE_FAIL_IMMEDIATELY or exclusive).toUInt()
            val isLocked = LockFileEx(
                Win32Results.handleOf(handle),
                flags,
                0u,
                low(size),
                high(size),
                overlapped.ptr,
            ) != 0
            Win32Results.checked(isLocked)
        }
    }

    override fun unlock(handle: Long, position: Long, size: Long): Long {
        if (position < 0 || size < 0) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val overlapped = alloc<_OVERLAPPED>()
            placed(overlapped, position)
            val isUnlocked =
                UnlockFileEx(Win32Results.handleOf(handle), 0u, low(size), high(size), overlapped.ptr) != 0
            Win32Results.checked(isUnlocked)
        }
    }

    private fun placed(overlapped: _OVERLAPPED, position: Long) {
        val isAppending = position == APPEND
        overlapped.Offset = AT_END.takeIf { isAppending } ?: low(position)
        overlapped.OffsetHigh = AT_END.takeIf { isAppending } ?: high(position)
    }

    private fun isInside(bytes: ByteArray, offset: Int, length: Int): Boolean =
        offset >= 0 && length > 0 && offset <= bytes.size - length

    private fun low(value: Long): UInt = (value and LOW_MASK).toUInt()

    private fun high(value: Long): UInt = (value ushr Int.SIZE_BITS).toUInt()
}
