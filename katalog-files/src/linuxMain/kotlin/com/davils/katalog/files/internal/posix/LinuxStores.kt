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

import com.davils.katalog.files.FileStore
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.Transfers
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.using
import com.davils.katalog.files.internal.disk.valueOrNull
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.linux.statvfs

private const val MOUNTS: String = "/proc/self/mountinfo"
private const val MAX_MOUNT_TABLE: Int = 4_194_304
private const val READ_ONLY_FLAG: ULong = 1u

internal fun mountedStore(path: String): Raw<FileStore> = LibcSystem.realPath(path).then { real ->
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

private fun space(path: String): Raw<Triple<Long, Usable, Long>> = memScoped {
    val info = alloc<statvfs>()
    LibcErrors.checked({ statvfs(path, info.ptr).toLong() }) {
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
    val api = PosixApi(entries = LinuxEntries, io = LibcIo, system = LibcSystem)
    val bytes = opened.then { descriptor ->
        PosixFile(
            api,
            descriptor,
        ).using { file -> Transfers.readAll(file, MAX_MOUNT_TABLE) }
    }
    val text = bytes.valueOrNull()?.decodeToString() ?: return null
    return MountTable.find(MountTable.parse(text), path)
}
