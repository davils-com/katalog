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
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.windows.DeviceIoControl
import platform.windows.FSCTL_GET_REPARSE_POINT
import platform.windows.FSCTL_SET_REPARSE_POINT
import platform.windows.SetFileInformationByHandle
import platform.windows._FILE_INFO_BY_HANDLE_CLASS

@DavilsPlatformBinding
internal object Win32Information : NtInformationApi {
    private const val STAT_SIZE: Int = 72
    private const val IDENTITY_SIZE: Int = 24
    private const val STAT_CLASS: Int = 68
    private const val IDENTITY_CLASS: Int = 59
    private const val RENAME_CLASS: Int = 65
    private const val LINK_CLASS: Int = 72
    private const val DISPOSITION_CLASS: Int = 64
    private const val DIRECTORY_CLASS: Int = 2
    private const val RESTART: UByte = 1u
    private const val CONTINUE: UByte = 0u
    private const val REPLACE_IF_EXISTS: Long = 0x1
    private const val POSIX_SEMANTICS: Long = 0x2
    private const val DELETE: Long = 0x1
    private const val IO_STATUS_SIZE: Int = 16
    private const val ROOT_OFFSET: Int = 8
    private const val NAME_LENGTH_OFFSET: Int = 16
    private const val NAME_OFFSET: Int = 20
    private const val BASIC_SIZE: Int = 40
    private const val ACCESS_OFFSET: Int = 8
    private const val WRITE_OFFSET: Int = 16
    private const val ATTRIBUTES_OFFSET: Int = 32
    private const val INT_SIZE: Int = 4
    private const val LONG_SIZE: Int = 8
    private const val MAX_NAME_CHARACTERS: Int = 32_767

    override fun stat(handle: Long, target: ByteArray): Long = queried(handle, target, STAT_SIZE, STAT_CLASS)

    override fun identify(handle: Long, target: ByteArray): Long =
        queried(handle, target, IDENTITY_SIZE, IDENTITY_CLASS)

    override fun readDirectory(handle: Long, target: ByteArray, isRestarting: Boolean): Long {
        val query = NtLibrary.queryDirectory
        if (query == null || target.isEmpty()) return Win32Results.refused(refusalOf(query == null))
        val restart = RESTART.takeIf { isRestarting } ?: CONTINUE
        return memScoped {
            val status = allocArray<ByteVar>(IO_STATUS_SIZE)
            val queried = target.usePinned { pinned ->
                query(
                    Win32Results.handleOf(handle),
                    null,
                    null,
                    null,
                    status,
                    pinned.addressOf(0),
                    target.size.toUInt(),
                    DIRECTORY_CLASS,
                    0u,
                    null,
                    restart,
                )
            }
            Win32Results.status(queried, target.size.toLong())
        }
    }

    override fun rename(handle: Long, targetParent: Long, name: String, isReplacing: Boolean): Long {
        val replacing = REPLACE_IF_EXISTS.takeIf { isReplacing } ?: 0
        return named(
            handle = handle,
            parent = targetParent,
            name = name,
            flags = POSIX_SEMANTICS or replacing,
            kind = RENAME_CLASS,
        )
    }

    override fun link(handle: Long, targetParent: Long, name: String): Long =
        named(handle = handle, parent = targetParent, name = name, flags = POSIX_SEMANTICS, kind = LINK_CLASS)

    override fun dispose(handle: Long): Long = memScoped {
        val record = allocArray<ByteVar>(INT_SIZE)
        Win32Results.put(record, offset = 0, value = DELETE or POSIX_SEMANTICS, size = INT_SIZE)
        informationSet(handle, record, INT_SIZE, DISPOSITION_CLASS)
    }

    override fun readReparse(handle: Long, target: ByteArray): Long {
        if (target.isEmpty()) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val returned = alloc<UIntVar>()
            target.usePinned { pinned ->
                val isRead = DeviceIoControl(
                    Win32Results.handleOf(handle),
                    FSCTL_GET_REPARSE_POINT.toUInt(),
                    null,
                    0u,
                    pinned.addressOf(0),
                    target.size.toUInt(),
                    returned.ptr,
                    null,
                ) != 0
                Win32Results.checked(isRead, returned.value.toLong())
            }
        }
    }

    override fun writeReparse(handle: Long, source: ByteArray, length: Int): Long {
        if (length !in 1..source.size) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val returned = alloc<UIntVar>()
            source.usePinned { pinned ->
                val isWritten = DeviceIoControl(
                    Win32Results.handleOf(handle),
                    FSCTL_SET_REPARSE_POINT.toUInt(),
                    pinned.addressOf(0),
                    length.toUInt(),
                    null,
                    0u,
                    returned.ptr,
                    null,
                ) != 0
                Win32Results.checked(isWritten)
            }
        }
    }

    override fun setBasic(handle: Long, times: NtTimes, attributes: Int): Long = memScoped {
        val basic = allocArray<ByteVar>(BASIC_SIZE)
        repeat(BASIC_SIZE) { index -> basic[index] = 0 }
        Win32Results.put(basic, offset = 0, value = times.creation, size = LONG_SIZE)
        Win32Results.put(basic, offset = ACCESS_OFFSET, value = times.lastAccess, size = LONG_SIZE)
        Win32Results.put(basic, offset = WRITE_OFFSET, value = times.lastWrite, size = LONG_SIZE)
        Win32Results.put(basic, offset = ATTRIBUTES_OFFSET, value = attributes.toLong(), size = INT_SIZE)
        val isSet = SetFileInformationByHandle(
            Win32Results.handleOf(handle),
            _FILE_INFO_BY_HANDLE_CLASS.FileBasicInfo,
            basic,
            BASIC_SIZE.toUInt(),
        ) != 0
        Win32Results.checked(isSet)
    }

    override fun ownerSid(handle: Long, target: ByteArray): Long = Win32Sids.owner(handle, target)

    private fun queried(handle: Long, target: ByteArray, size: Int, kind: Int): Long {
        val query = NtLibrary.queryInformation
        if (query == null || target.size < size) return Win32Results.refused(refusalOf(query == null))
        return memScoped {
            val status = allocArray<ByteVar>(IO_STATUS_SIZE)
            val queried = target.usePinned { pinned ->
                query(Win32Results.handleOf(handle), status, pinned.addressOf(0), size.toUInt(), kind)
            }
            Win32Results.status(queried)
        }
    }

    private fun named(handle: Long, parent: Long, name: String, flags: Long, kind: Int): Long {
        val isRefused = name.isEmpty() || name.length > MAX_NAME_CHARACTERS
        if (isRefused) return Win32Results.refused(Win32Results.INVALID_PARAMETER)
        return memScoped {
            val nameBytes = name.length * Short.SIZE_BYTES
            val size = NAME_OFFSET + nameBytes + Short.SIZE_BYTES
            val record = allocArray<ByteVar>(size)
            repeat(size) { index -> record[index] = 0 }
            Win32Results.put(record, offset = 0, value = flags, size = INT_SIZE)
            Win32Results.put(record, offset = ROOT_OFFSET, value = parent, size = LONG_SIZE)
            Win32Results.put(record, NAME_LENGTH_OFFSET, nameBytes.toLong(), size = INT_SIZE)
            name.forEachIndexed { index, character ->
                val offset = NAME_OFFSET + index * Short.SIZE_BYTES
                Win32Results.put(record, offset, character.code.toLong(), size = Short.SIZE_BYTES)
            }
            informationSet(handle, record, size, kind)
        }
    }

    private fun MemScope.informationSet(handle: Long, record: CPointer<ByteVar>, size: Int, kind: Int): Long {
        val set = NtLibrary.setInformation ?: return Win32Results.refused(Win32Results.PROCEDURE_NOT_FOUND)
        val status = allocArray<ByteVar>(IO_STATUS_SIZE)
        return Win32Results.status(set(Win32Results.handleOf(handle), status, record, size.toUInt(), kind))
    }

    private fun refusalOf(isMissing: Boolean): Long =
        Win32Results.PROCEDURE_NOT_FOUND.takeIf { isMissing } ?: Win32Results.INVALID_PARAMETER
}
