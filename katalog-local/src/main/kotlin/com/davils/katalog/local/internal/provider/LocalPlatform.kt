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

import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.internal.DiskSelection
import com.davils.katalog.local.internal.WatcherFactory
import com.davils.katalog.local.internal.host.LockTable
import com.davils.knot.platform.HostSystem

internal data class LocalPlatform(
    val disks: DiskSelection,
    val watchers: WatcherFactory,
    val locks: LockTable,
    val system: HostSystem,
    val isNativeLoaded: Boolean,
    val realPath: (HostPath) -> String,
)
