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
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.Transfers
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.using
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.processVariable
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.linux.statvfs
import platform.posix.free
import platform.posix.getcwd
import platform.posix.getgrgid_r
import platform.posix.getgrnam_r
import platform.posix.getpwnam_r
import platform.posix.getpwuid_r
import platform.posix.group
import platform.posix.passwd
import platform.posix.realpath
import platform.posix.usleep

private const val MOUNTS: String = "/proc/self/mountinfo"
private const val TEMPORARY_VARIABLE: String = "TMPDIR"
private const val DEFAULT_TEMPORARY: String = "/tmp"
private const val NAME_BUFFER: Int = 16_384
private const val MAX_MOUNT_TABLE: Int = 4_194_304
private const val READ_ONLY_FLAG: ULong = 1u
private const val UTF8_WIDTH: Int = 3
private const val MICROS_PER_MILLI: Long = 1_000

@DavilsPlatformBinding
internal object LinuxSystem : PosixSystem {
    override val isNativeWatch: Boolean = true

    override fun currentDirectory(): Raw<String> = memScoped {
        val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
        val buffer = allocArray<ByteVar>(size)
        val found = getcwd(buffer, size.convert())
        found?.let { Raw.Ok(it.toKString()) } ?: LinuxErrors.failed()
    }

    override fun realPath(path: String): Raw<String> {
        val resolved = realpath(path, null) ?: return LinuxErrors.failed()
        val text = resolved.toKString()
        free(resolved)
        return Raw.Ok(text)
    }

    override fun temporaryDirectory(): String {
        val configured = processVariable(TEMPORARY_VARIABLE)
        val isUsable = configured != null && configured.startsWith('/')
        return configured.takeIf { isUsable } ?: DEFAULT_TEMPORARY
    }

    override fun store(path: String): Raw<FileStore> = realPath(path).then { real ->
        space(real).map { [total, usable, free] ->
            val mount = mountOf(real)
            FileStore(
                name = mount?.source.orEmpty(),
                type = mount?.type.orEmpty(),
                isReadOnly = usable.isReadOnly,
                totalSpace = total,
                usableSpace = usable.bytes,
                unallocatedSpace = free,
            )
        }
    }

    override fun userId(name: String): Raw<Int> = memScoped {
        val entry = alloc<passwd>()
        val result = alloc<CPointerVar<passwd>>()
        val buffer = allocArray<ByteVar>(NAME_BUFFER)
        val code = getpwnam_r(name, entry.ptr, buffer, NAME_BUFFER.convert(), result.ptr)
        found(
            code,
            result.value
                ?.pointed
                ?.pw_uid
                ?.toInt(),
        )
    }

    override fun groupId(name: String): Raw<Int> = memScoped {
        val entry = alloc<group>()
        val result = alloc<CPointerVar<group>>()
        val buffer = allocArray<ByteVar>(NAME_BUFFER)
        val code = getgrnam_r(name, entry.ptr, buffer, NAME_BUFFER.convert(), result.ptr)
        found(
            code,
            result.value
                ?.pointed
                ?.gr_gid
                ?.toInt(),
        )
    }

    override fun userName(id: Int): String? = memScoped {
        val entry = alloc<passwd>()
        val result = alloc<CPointerVar<passwd>>()
        val buffer = allocArray<ByteVar>(NAME_BUFFER)
        getpwuid_r(id.convert(), entry.ptr, buffer, NAME_BUFFER.convert(), result.ptr)
        textOf(result.value?.pointed?.pw_name)
    }

    override fun groupName(id: Int): String? = memScoped {
        val entry = alloc<group>()
        val result = alloc<CPointerVar<group>>()
        val buffer = allocArray<ByteVar>(NAME_BUFFER)
        getgrgid_r(id.convert(), entry.ptr, buffer, NAME_BUFFER.convert(), result.ptr)
        textOf(result.value?.pointed?.gr_name)
    }

    override fun watch(path: String, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
        InotifyWatch.opened(path, isRecursive, limits)

    override fun pause(millis: Long) {
        val _ = usleep((millis * MICROS_PER_MILLI).convert())
    }

    private fun found(code: Int, id: Int?): Raw<Int> {
        if (code != 0) return LinuxErrors.failed(code)
        return id?.let { Raw.Ok(it) } ?: FileError.NotFound.failed()
    }

    private fun textOf(pointer: CPointer<ByteVar>?): String? = pointer?.toKString()

    private fun space(path: String): Raw<Triple<Long, Usable, Long>> = memScoped {
        val info = alloc<statvfs>()
        LinuxErrors.checked({ statvfs(path, info.ptr).toLong() }) {
            val unit = info.f_frsize.toLong()
            val usable = Usable(
                bytes = info.f_bavail.toLong() * unit,
                isReadOnly = info.f_flag and READ_ONLY_FLAG != 0uL,
            )
            Triple(info.f_blocks.toLong() * unit, usable, info.f_bfree.toLong() * unit)
        }
    }

    private fun mountOf(path: String): Mount? {
        val request = OpenRequest.read(isFollowingLinks = true)
        val opened = LinuxEntries.openFileAt(LinuxCalls.AT_FDCWD.toInt(), MOUNTS, request, mode = 0)
        val api = PosixApi(entries = LinuxEntries, io = LinuxIo, system = this)
        val bytes = opened.then { descriptor ->
            PosixFile(
                api,
                descriptor,
            ).using { file -> Transfers.readAll(file, MAX_MOUNT_TABLE) }
        }
        val text = bytes.valueOrNull()?.decodeToString() ?: return null
        return MountTable.find(MountTable.parse(text), path)
    }

    private class Usable(val bytes: Long, val isReadOnly: Boolean)
}
