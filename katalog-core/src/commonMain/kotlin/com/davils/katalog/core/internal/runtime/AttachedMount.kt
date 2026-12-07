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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.ignore.IgnoreRules
import com.davils.katalog.core.internal.layer.Lease
import com.davils.katalog.core.internal.log.LogNotes
import com.davils.katalog.core.internal.watch.MountWatcher
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.mount.MountConfiguration
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.FileProvider

internal class AttachedMount(
    val configuration: MountConfiguration,
    val provider: FileProvider,
    val limits: FileLimits,
    val ignore: IgnoreRules,
    val resilience: Resilience,
    val archive: Lease?,
    val notes: LogNotes?,
) {
    var watcher: MountWatcher? = null

    val scheme: Scheme get() = configuration.scheme

    val sensitivity: CaseSensitivity get() = configuration.caseSensitivity
}
