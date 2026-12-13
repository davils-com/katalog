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

import com.davils.katalog.files.Change
import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FileException
import com.davils.katalog.files.NativeUse
import com.davils.katalog.local.LocalProvider
import com.davils.katalog.local.LocalProviderBuilder
import com.davils.katalog.local.WatcherPreference
import com.davils.katalog.local.internal.provider.LocalPlatform
import com.davils.katalog.local.localProvider
import com.davils.knot.platform.HostSystem
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.CoroutineContext

internal object Platforms {
    private val current: LocalPlatform = LocalPlatform.current

    fun of(
        system: HostSystem = current.system,
        diskOf: (CoroutineContext, NativeUse) -> Disk = current.diskOf,
        changesOf: (DiskDirectory) -> Flow<Change> = current.changesOf,
        isNativeWatch: (Disk) -> Boolean = current.isNativeWatch,
        isAccessConfined: (Disk) -> Boolean = current.isAccessConfined,
    ): LocalPlatform = LocalPlatform(
        system = system,
        diskOf = diskOf,
        changesOf = changesOf,
        isNativeWatch = isNativeWatch,
        isAccessConfined = isAccessConfined,
    )

    fun refusingJdk(failure: FileException): LocalPlatform = of(
        diskOf = { context, native ->
            failure.takeIf { native == NativeUse.Never }?.let { refusal -> throw refusal }
            current.diskOf(context, native)
        },
    )

    fun provider(
        root: DiskDirectory,
        platform: LocalPlatform = current,
        block: LocalProviderBuilder.() -> Unit = {},
    ): LocalProvider = localProvider(platform) {
        this.root = root.hostPath
        watcher = WatcherPreference.Disabled
        block()
    }
}
