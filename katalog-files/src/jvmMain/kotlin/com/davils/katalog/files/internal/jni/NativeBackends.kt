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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FilesBackend
import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.jdk.JdkBackend
import com.davils.katalog.files.internal.posix.PosixApi
import com.davils.katalog.files.internal.posix.PosixBackend
import com.davils.knot.platform.HostSystem
import com.davils.kore.core.annotation.DavilsInternal

internal object NativeBackends {
    fun of(system: HostSystem, isLoaded: () -> Boolean): FileBackend {
        val isWindows = system == HostSystem.Windows
        val platform = PosixPlatform.of(system)
        val isNative = (isWindows || platform != null) && isLoaded()
        val native = NativeWindowsBackend.takeIf { isWindows } ?: platform?.let(::posix)
        return native.takeIf { isNative } ?: JdkBackend
    }

    private fun posix(platform: PosixPlatform): FileBackend {
        val entries = JniPosixEntries(platform)
        val io = JniPosixIo(platform)
        val watcher = InotifyWatch.opened(platform, entries, io).takeIf { platform.isInotify }
            ?: FsEventsWatch.opened(platform).takeIf { platform.isFsEvents }
        val system = JvmPosixSystem(platform, watcher)
        return PosixBackend(
            api = PosixApi(entries = entries, io = io, system = system),
            kind = FilesBackend.JdkWithNative,
            fallback = JdkBackend,
        )
    }
}
