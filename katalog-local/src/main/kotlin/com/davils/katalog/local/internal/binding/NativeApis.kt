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

package com.davils.katalog.local.internal.binding

import com.davils.katalog.directories.toNioPath
import com.davils.katalog.local.internal.DiskSelection
import com.davils.katalog.local.internal.WatcherFactory
import com.davils.katalog.local.internal.posix.JdkDiskApi
import com.davils.katalog.local.internal.watch.DirectoryChangesApi
import com.davils.katalog.local.internal.watch.FsEventsApi
import com.davils.katalog.local.internal.watch.JdkWatchServiceApi
import com.davils.katalog.local.internal.watch.NativeDirectoryChangesApi
import com.davils.katalog.local.internal.watch.NativeFsEventsApi
import com.davils.katalog.local.internal.windows.JdkWindowsRoots
import com.davils.katalog.local.internal.windows.NativeWindowsFileApi
import com.davils.katalog.local.internal.windows.WindowsCalls
import com.davils.katalog.local.internal.windows.WindowsDiskApi
import com.davils.katalog.local.internal.windows.WindowsFileApi
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.platform.NativeLibrary

@DavilsPlatformBinding
internal object NativeApis {
    val windowsFiles: NativeLibrary<WindowsFileApi> = NativeLibrary {
        LocalNativeLoader.load()
        NativeWindowsFileApi
    }

    val fsEvents: NativeLibrary<FsEventsApi> = NativeLibrary {
        LocalNativeLoader.load()
        NativeFsEventsApi
    }

    val directoryChanges: NativeLibrary<DirectoryChangesApi> = NativeLibrary {
        LocalNativeLoader.load()
        NativeDirectoryChangesApi
    }

    fun disks(): DiskSelection = DiskSelection(
        posix = { JdkDiskApi },
        nativePosix = { null },
        windows = { windowsFiles.api?.let { api -> WindowsDiskApi(WindowsCalls(api), JdkWindowsRoots::create) } },
    )

    fun watchers(): WatcherFactory = WatcherFactory(
        jdk = { path -> JdkWatchServiceApi.open(path.toNioPath()) },
        fsEvents = fsEvents.api,
        directoryChanges = directoryChanges.api,
    )
}
