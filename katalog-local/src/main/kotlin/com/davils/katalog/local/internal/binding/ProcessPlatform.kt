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

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.toNioPath
import com.davils.katalog.local.internal.host.LockTable
import com.davils.katalog.local.internal.provider.LocalPlatform
import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

@DavilsPlatformBinding
internal object ProcessPlatform {
    private val locks: LockTable = LockTable(pollInterval = 10.milliseconds, timeSource = TimeSource.Monotonic)

    val current: LocalPlatform by lazy {
        val system = Host.current.system
        LocalPlatform(
            disks = NativeApis.disks(),
            watchers = NativeApis.watchers(),
            locks = locks,
            system = system,
            isNativeLoaded = isNativeLoaded(system),
            realPath = ::realPathOf,
        )
    }

    private fun isNativeLoaded(system: HostSystem): Boolean = when (system) {
        HostSystem.MacOs -> NativeApis.fsEvents.api != null

        HostSystem.Windows -> NativeApis.directoryChanges.api != null

        HostSystem.Linux, HostSystem.Android, HostSystem.Ios, HostSystem.ChromeOs, HostSystem.FreeBsd,
        HostSystem.Unknown,
        -> false
    }

    private fun realPathOf(path: HostPath): String {
        val real = runCatching { path.toNioPath().toRealPath() }
        return real.getOrNull()?.toString() ?: path.toString()
    }
}
