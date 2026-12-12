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
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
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
import platform.osx.MNT_RDONLY
import platform.osx.statfs
import platform.posix._CS_DARWIN_USER_TEMP_DIR
import platform.posix.confstr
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

private const val TEMPORARY_VARIABLE: String = "TMPDIR"
private const val DEFAULT_TEMPORARY: String = "/tmp"
private const val NAME_BUFFER: Int = 16_384
private const val MICROS_PER_MILLI: Long = 1_000
private const val UTF8_WIDTH: Int = 3

@DavilsPlatformBinding
internal object MacosSystem : PosixSystem {
    override val isNativeWatch: Boolean = false

    override fun currentDirectory(): Raw<String> = memScoped {
        val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
        val buffer = allocArray<ByteVar>(size)
        val found = getcwd(buffer, size.convert())
        found?.let { Raw.Ok(it.toKString()) } ?: MacosErrors.failed()
    }

    override fun realPath(path: String): Raw<String> {
        val resolved = realpath(path, null) ?: return MacosErrors.failed()
        val text = resolved.toKString()
        free(resolved)
        return Raw.Ok(text)
    }

    override fun temporaryDirectory(): String {
        val configured = processVariable(TEMPORARY_VARIABLE)
        val isUsable = configured != null && configured.startsWith('/')
        return configured.takeIf { isUsable } ?: userTemporaryDirectory() ?: DEFAULT_TEMPORARY
    }

    override fun store(path: String): Raw<FileStore> = memScoped {
        val info = alloc<statfs>()
        MacosErrors.checked({ statfs(path, info.ptr).toLong() }) {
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

    override fun pause(millis: Long) {
        val _ = usleep((millis * MICROS_PER_MILLI).convert())
    }

    private fun found(code: Int, id: Int?): Raw<Int> {
        if (code != 0) return MacosErrors.failed(code)
        return id?.let { Raw.Ok(it) } ?: FileError.NotFound.failed()
    }

    private fun textOf(pointer: CPointer<ByteVar>?): String? = pointer?.toKString()

    private fun userTemporaryDirectory(): String? = memScoped {
        val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
        val buffer = allocArray<ByteVar>(size)
        val length = confstr(_CS_DARWIN_USER_TEMP_DIR, buffer, size.convert()).toInt()
        val isUsable = length in 2..size
        val text = buffer.toKString()
        text.trimEnd('/').takeIf { isUsable }
    }
}
