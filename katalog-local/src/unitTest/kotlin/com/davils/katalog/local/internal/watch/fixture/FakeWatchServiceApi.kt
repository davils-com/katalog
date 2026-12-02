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

package com.davils.katalog.local.internal.watch.fixture

import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.watch.WatchServiceApi
import com.davils.katalog.local.internal.watch.WatchSignal

internal class FakeWatchServiceApi : WatchServiceApi {
    private var next: Long = 0

    val directories: MutableSet<List<String>> = LinkedHashSet()
    val registered: MutableMap<Long, List<String>> = LinkedHashMap()
    val cancelled: MutableList<Long> = ArrayList()
    val signals: ArrayDeque<HostResult<WatchSignal?>> = ArrayDeque()
    val refused: MutableSet<List<String>> = LinkedHashSet()
    var isListingRefused: Boolean = false
    var isClosed: Boolean = false

    fun tokenOf(names: List<String>): Long = registered.entries
        .first { (_, registeredNames) -> registeredNames == names }
        .key

    override fun register(names: List<String>): HostResult<Long> {
        if (names in refused) return HostFailure.Limit.failed()
        next += 1
        registered[next] = names
        return HostResult.Ok(next)
    }

    override fun cancel(token: Long) {
        cancelled.add(token)
    }

    override fun subdirectories(names: List<String>, limit: Int): HostResult<List<String>> {
        if (isListingRefused) return HostFailure.AccessDenied.failed()
        val children = directories.filter { directory ->
            directory.size == names.size + 1 &&
                directory.take(
                    names.size,
                ) == names
        }
        return HostResult.Ok(children.map { directory -> directory.last() }.take(limit))
    }

    override fun isDirectory(names: List<String>): Boolean = names in directories

    override fun poll(timeoutMillis: Long): HostResult<WatchSignal?> = signals.removeFirstOrNull() ?: HostResult.Ok(
        null,
    )

    override fun close() {
        isClosed = true
    }
}
