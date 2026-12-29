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

import com.davils.katalog.core.FileSystem
import com.davils.katalog.core.fileSystem
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.create
import com.davils.katalog.local.WatcherPreference
import com.davils.katalog.local.local
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val ATTEMPTS: Int = 3

internal const val NOT_FOUND: String = "not_found"
internal val LOCAL: Scheme = Scheme.of("local")

internal suspend fun mounted(
    preference: WatcherPreference,
    attempts: Int = ATTEMPTS,
    block: suspend (FileSystem, DiskDirectory, DiskDirectory) -> Unit,
) = scratch { directory ->
    val root = directory.directory("root")
    root.create()
    coroutineScope {
        val files = fileSystem(this) {
            mount(LOCAL) {
                local {
                    this.root = root.hostPath
                    watcher = preference
                }
            }
            watcherBackoff {
                initial = 10.milliseconds
                maximum = 50.milliseconds
                maxConsecutiveFailures = attempts
            }
        }
        try {
            withTimeout(30.seconds) { files.mount(LOCAL)?.watcherState?.first { it is WatcherState.Watching } }
            block(files, root, directory.directory("elsewhere"))
        } finally {
            withContext(NonCancellable) { files.close() }
        }
    }
}
