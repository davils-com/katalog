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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.files.Change
import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.NativeUse
import com.davils.katalog.files.changes
import com.davils.katalog.local.LocalLimits
import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.CoroutineContext

internal class LocalPlatform(
    val system: HostSystem,
    val diskOf: (CoroutineContext, NativeUse) -> Disk,
    val changesOf: (DiskDirectory) -> Flow<Change>,
    val isNativeWatch: (Disk) -> Boolean,
    val isAccessConfined: (Disk) -> Boolean,
) {
    companion object {
        val current: LocalPlatform = LocalPlatform(
            system = Host.current.system,
            diskOf = ::diskOf,
            changesOf = { directory -> directory.changes(recursive = true) },
            isNativeWatch = { disk -> disk.capabilities.isNativeWatch },
            isAccessConfined = { disk -> disk.capabilities.isAccessConfined },
        )

        fun diskOf(context: CoroutineContext, native: NativeUse): Disk = Disk(context) {
            this.native = native
            limits {
                maxListEntries = LocalLimits.MAX_DIRECTORY_ENTRIES
                maxWalkEntries = LocalLimits.MAX_WATCHED_DIRECTORIES
            }
        }
    }
}
