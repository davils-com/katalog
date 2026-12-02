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

package com.davils.katalog.core.internal.refresh

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.internal.runtime.Changes
import com.davils.katalog.core.internal.runtime.Mutations
import com.davils.katalog.core.internal.snapshot.NodeTable
import com.davils.katalog.core.internal.snapshot.Snapshot
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.getOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal class RefreshRun(
    private val snapshot: Snapshot,
    private val mutations: Mutations,
    private val changes: Changes,
    private val ignoring: (Path) -> (List<String>) -> Boolean,
    parallelism: Int,
) {
    private val listings: Semaphore = Semaphore(parallelism)

    suspend fun execute(requests: List<RefreshRequest>): FileChangeBatch {
        val events = mutableListOf<FileEvent>()
        val origin = requests.fold(ChangeOrigin.Own) { highest, request -> maxOf(a = highest, b = request.origin) }
        requests.forEach { request -> refresh(request, events) }
        changes.publish(events, origin)
        return FileChangeBatch(snapshot.version, events, origin)
    }

    private suspend fun refresh(request: RefreshRequest, events: MutableList<FileEvent>) {
        when (val attributes = mutations.stat(request.path, FileOperation.List, isGated = false)) {
            is FileResult.Success -> {
                when (val observed = changes.observed(request.path, attributes.value, events)) {
                    is ProviderResult.Success -> if (observed.value.attributes.isDirectory) descend(request, events)
                    is ProviderResult.Failure -> failed(request.path, observed.failure, events)
                }
            }

            is FileResult.Failure -> {
                failed(request.path, attributes.failure, events)
            }
        }
    }

    private suspend fun descend(request: RefreshRequest, events: MutableList<FileEvent>) {
        val isIgnored = ignoring(request.path)
        var level = listOf(request.path)
        var depth = 0
        while (level.isNotEmpty()) {
            val listed = listedLevel(level)
            val isDescending = request.isRecursive && depth < request.maxDepth
            val next = listed.flatMap { (path, listing) ->
                applied(path = path, listing = listing, isIgnored = isIgnored, events = events)
            }
            level = next.takeIf { isDescending }.orEmpty()
            depth++
        }
    }

    private suspend fun listedLevel(level: List<Path>): List<Pair<Path, FileResult<List<DirectoryEntry>>>> =
        coroutineScope {
            val pending = level.map { path ->
                async { listings.withPermit { path to mutations.list(path, FileOperation.List, isGated = false) } }
            }
            pending.awaitAll()
        }

    private suspend fun applied(
        path: Path,
        listing: FileResult<List<DirectoryEntry>>,
        isIgnored: (List<String>) -> Boolean,
        events: MutableList<FileEvent>,
    ): List<Path> = when (listing) {
        is FileResult.Success -> {
            val facts = changes.listed(path = path, entries = listing.value, isIgnored = isIgnored, sink = events)
            val children = facts.getOrNull().orEmpty()
            val directories = children.filter { child ->
                child.attributes.isDirectory &&
                    !isIgnored(
                        child.path.segments,
                    )
            }
            directories.map { child -> child.path }
        }

        is FileResult.Failure -> {
            failed(listing.path, listing.failure, events)
            emptyList()
        }
    }

    private fun failed(path: Path, failure: FileFailure, events: MutableList<FileEvent>) {
        snapshot.locked {
            val known = find(path)
            val isGone = failure == FileFailure.NotFound
            if (isGone && known != NodeTable.NONE) remove(known, events)
            if (!isGone) resynchronized(path, events)
        }
    }
}
