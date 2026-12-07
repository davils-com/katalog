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

package com.davils.katalog.local.fixture

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalProvider
import com.davils.katalog.local.LocalProviderBuilder
import com.davils.katalog.local.WatcherPreference
import com.davils.katalog.local.internal.DiskSelection
import com.davils.katalog.local.internal.WatcherFactory
import com.davils.katalog.local.internal.host.DiskApi
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.fixture.lockTable
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.katalog.local.internal.provider.LocalPlatform
import com.davils.katalog.local.internal.watch.WatchServiceApi
import com.davils.katalog.local.internal.watch.fixture.FakeWatchServiceApi
import com.davils.katalog.local.localProvider
import com.davils.knot.platform.HostSystem

internal object Platforms {
    fun of(
        vararg disks: DiskApi,
        system: HostSystem = HostSystem.Linux,
        watchService: () -> HostResult<WatchServiceApi> = { HostResult.Ok(FakeWatchServiceApi()) },
    ): LocalPlatform = LocalPlatform(
        disks = DiskSelection(posix = { disks.first() }, nativePosix = { disks.getOrNull(1) }, windows = { null }),
        watchers = WatcherFactory(jdk = { watchService() }, fsEvents = null, directoryChanges = null),
        locks = lockTable(),
        system = system,
        isNativeLoaded = false,
        realPath = { path -> path.toString() },
    )

    fun provider(platform: LocalPlatform, block: LocalProviderBuilder.() -> Unit = {}): LocalProvider =
        localProvider(platform) {
            style = PathStyle.Posix
            root = posixRoot
            watcher = WatcherPreference.Disabled
            block()
        }
}
