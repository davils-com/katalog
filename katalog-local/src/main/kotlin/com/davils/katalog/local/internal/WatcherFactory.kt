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

package com.davils.katalog.local.internal

import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.then
import com.davils.katalog.local.internal.watch.DirectoryChangesApi
import com.davils.katalog.local.internal.watch.DirectoryChangesWatcher
import com.davils.katalog.local.internal.watch.FsEventsApi
import com.davils.katalog.local.internal.watch.FsEventsDecoder
import com.davils.katalog.local.internal.watch.FsEventsWatcher
import com.davils.katalog.local.internal.watch.JdkWatcher
import com.davils.katalog.local.internal.watch.WatchServiceApi
import com.davils.katalog.local.internal.watch.Watcher

private const val LATENCY_MILLIS: Int = 50

internal class WatcherFactory(
    private val jdk: (HostPath) -> HostResult<WatchServiceApi>,
    private val fsEvents: FsEventsApi?,
    private val directoryChanges: DirectoryChangesApi?,
) {
    fun open(kind: WatcherKind, root: WatchRoot): HostResult<Watcher?> = when (kind) {
        WatcherKind.None -> HostResult.Ok(null)

        WatcherKind.Jdk -> jdk(
            root.path,
        ).then { api -> JdkWatcher.start(api, LocalLimits.MAX_WATCHED_DIRECTORIES, root.path.style) }

        WatcherKind.FsEvents -> fsEventsOf(root)

        WatcherKind.DirectoryChanges -> directoryChangesOf(root)
    }

    private fun fsEventsOf(root: WatchRoot): HostResult<Watcher?> {
        val api = fsEvents ?: return HostFailure.Unsupported.failed()
        val decoder = FsEventsDecoder(listOf(root.path.toString(), root.realPath), root.exists)
        return FsEventsWatcher
            .start(
                api = api,
                root = root.realPath,
                decoder = decoder,
                latencyMillis = LATENCY_MILLIS,
            )
    }

    private fun directoryChangesOf(root: WatchRoot): HostResult<Watcher?> {
        val api = directoryChanges ?: return HostFailure.Unsupported.failed()
        return DirectoryChangesWatcher.start(api, root.path.toExtendedText())
    }
}
