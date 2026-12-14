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
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value

@DavilsPlatformBinding
internal object Win32Io : NtIoApi {
    private const val APPEND: Long = -1
    private const val END_OF_FILE_CLASS: Int = 20
    private const val END_OF_FILE: Int = 0xC0000011L.toInt()
    private const val FAIL_IMMEDIATELY: UByte = 1u
    private const val EXCLUSIVE: UByte = 1u
    private const val SHARED: UByte = 0u

    override fun read(handle: Long, position: Long, target: ByteArray, offset: Int, length: Int): Long {
        val isRefused = position < 0 || !isInside(target, offset, length)
        val call = NtLibrary.readFile
        if (isRefused || call == null) return Win32Results.refused(refusalOf(isRefused))
        return memScoped {
            val block = allocArray<ByteVar>(Win32Results.IO_STATUS_SIZE)
            val start = longOf(position)
            val status = target.usePinned { pinned ->
                val buffer = pinned.addressOf(offset)
                call(Win32Results.handleOf(handle), null, null, null, block, buffer, length.toUInt(), start, null)
            }
            0L.takeIf { status == END_OF_FILE } ?: Win32Results.transferred(status, block)
        }
    }

    override fun write(handle: Long, position: Long, source: ByteArray, offset: Int, length: Int): Long {
        val isRefused = position < APPEND || !isInside(source, offset, length)
        val call = NtLibrary.writeFile
        if (isRefused || call == null) return Win32Results.refused(refusalOf(isRefused))
        return memScoped {
            val block = allocArray<ByteVar>(Win32Results.IO_STATUS_SIZE)
            val start = longOf(position)
            val status = source.usePinned { pinned ->
                val buffer = pinned.addressOf(offset)
                call(Win32Results.handleOf(handle), null, null, null, block, buffer, length.toUInt(), start, null)
            }
            Win32Results.transferred(status, block)
        }
    }

    override fun flush(handle: Long): Long {
        val call = NtLibrary.flushFile ?: return Win32Results.refused(Win32Results.PROCEDURE_NOT_FOUND)
        return memScoped {
            val block = allocArray<ByteVar>(Win32Results.IO_STATUS_SIZE)
            Win32Results.status(call(Win32Results.handleOf(handle), block))
        }
    }

    override fun truncate(handle: Long, size: Long): Long {
        val call = NtLibrary.setInformation
        if (size < 0 || call == null) return Win32Results.refused(refusalOf(size < 0))
        return memScoped {
            val block = allocArray<ByteVar>(Win32Results.IO_STATUS_SIZE)
            val end = longOf(size)
            val status = call(Win32Results.handleOf(handle), block, end, Long.SIZE_BYTES.toUInt(), END_OF_FILE_CLASS)
            Win32Results.status(status)
        }
    }

    override fun lock(handle: Long, position: Long, size: Long, isExclusive: Boolean): Long {
        val isRefused = position < 0 || size < 0
        val call = NtLibrary.lockFile
        if (isRefused || call == null) return Win32Results.refused(refusalOf(isRefused))
        return memScoped {
            val block = allocArray<ByteVar>(Win32Results.IO_STATUS_SIZE)
            val mode = EXCLUSIVE.takeIf { isExclusive } ?: SHARED
            val file = Win32Results.handleOf(handle)
            val status = call(file, null, null, null, block, longOf(position), longOf(size), 0u, FAIL_IMMEDIATELY, mode)
            Win32Results.status(status)
        }
    }

    override fun unlock(handle: Long, position: Long, size: Long): Long {
        val isRefused = position < 0 || size < 0
        val call = NtLibrary.unlockFile
        if (isRefused || call == null) return Win32Results.refused(refusalOf(isRefused))
        return memScoped {
            val block = allocArray<ByteVar>(Win32Results.IO_STATUS_SIZE)
            val status = call(Win32Results.handleOf(handle), block, longOf(position), longOf(size), 0u)
            Win32Results.status(status)
        }
    }

    private fun MemScope.longOf(value: Long): CPointer<LongVar> {
        val cell = alloc<LongVar>()
        cell.value = value
        return cell.ptr
    }

    private fun refusalOf(isRefused: Boolean): Long =
        Win32Results.INVALID_PARAMETER.takeIf { isRefused } ?: Win32Results.PROCEDURE_NOT_FOUND

    private fun isInside(bytes: ByteArray, offset: Int, length: Int): Boolean =
        offset >= 0 && length > 0 && offset <= bytes.size - length
}
