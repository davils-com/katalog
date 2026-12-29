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
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.posix.fchmod
import platform.posix.fdatasync
import platform.posix.fstat
import platform.posix.fsync
import platform.posix.stat

internal actual fun statOf(descriptor: Int): Raw<PosixStat> = memScoped {
    val info = alloc<stat>()
    LibcErrors.checked({ fstat(descriptor, info.ptr).toLong() }) { LinuxStats.of(info) }
}

internal actual fun changedMode(descriptor: Int, mode: Int): Raw<Unit> =
    LibcErrors.checked({ fchmod(descriptor, mode.convert()).toLong() }) { }

internal actual fun synced(descriptor: Int, isMetadata: Boolean): Raw<Unit> = LibcErrors.checked({
    when (isMetadata) {
        true -> fsync(descriptor).toLong()
        false -> fdatasync(descriptor).toLong()
    }
}) { }

internal actual fun descriptionLockCommand(): Int = LinuxCalls.F_OFD_SETLK

internal actual fun omittedTime(): Long = LinuxCalls.UTIME_OMIT

internal actual fun systemTemporaryDirectory(): String? = null

internal actual fun storeOf(path: String): Raw<FileStore> = mountedStore(path)

internal actual fun isWatchNative(): Boolean = true

internal actual fun watched(path: String, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
    InotifyWatch.opened(path, isRecursive, limits)
