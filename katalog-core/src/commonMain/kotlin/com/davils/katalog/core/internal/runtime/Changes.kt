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

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.internal.grammar.Names
import com.davils.katalog.core.internal.snapshot.EntryFacts
import com.davils.katalog.core.internal.snapshot.NodeRef
import com.davils.katalog.core.internal.snapshot.NodeTable
import com.davils.katalog.core.internal.snapshot.Snapshot
import com.davils.katalog.core.internal.snapshot.SnapshotWriter
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.getOrNull
import com.davils.katalog.core.provider.map
import kotlin.time.Duration

internal class Changes(
    private val snapshot: Snapshot,
    private val publisher: EventPublisher,
    private val telemetry: FileSystemTelemetry,
    private val operations: () -> Operations,
) {
    fun written(path: Path, attributes: FileAttributes) {
        commit(ChangeOrigin.Own) { events ->
            val known = find(path)
            val parent = find(parentOf(path))
            if (known != NodeTable.NONE) update(known, attributes, events)
            if (known == NodeTable.NONE && isLoaded(parent)) {
                recordAt(writer = this, parent = parent, path = path, attributes = attributes, events = events)
            }
        }
    }

    fun deleted(path: Path) {
        commit(ChangeOrigin.Own) { events ->
            val known = find(path)
            if (known != NodeTable.NONE) remove(known, events)
        }
    }

    fun moved(source: Path, target: Path, attributes: FileAttributes) {
        commit(ChangeOrigin.Own) { events ->
            val known = find(source)
            val parent = find(parentOf(target))
            val isRelocated = known != NodeTable.NONE && isLoaded(parent)
            if (isRelocated) {
                relocate(id = known, parent = parent, name = target.innermost.segments.last(), events = events)
                update(known, attributes, events)
            }
            if (!isRelocated && known != NodeTable.NONE) remove(known, events)
            if (!isRelocated && isLoaded(parent)) {
                recordAt(writer = this, parent = parent, path = target, attributes = attributes, events = events)
            }
        }
    }

    fun commit(origin: ChangeOrigin, block: SnapshotWriter.(MutableList<FileEvent>) -> Unit) {
        val events = mutableListOf<FileEvent>()
        snapshot.locked { block(events) }
        publish(events, origin)
    }

    fun publish(events: List<FileEvent>, origin: ChangeOrigin) {
        if (events.isEmpty()) return
        publisher.offer(FileChangeBatch(snapshot.version, events, origin))
        telemetry.nodes(snapshot.nodeCount)
    }

    suspend fun observed(
        path: Path,
        attributes: FileAttributes,
        sink: MutableList<FileEvent>? = null,
    ): ProviderResult<EntryFacts> {
        val parentPath = nodeParent(path) ?: return rootFacts(path)
        return when (val parent = materialise(parentPath)) {
            is ProviderResult.Success -> {
                observedBelow(
                    parentRef = parent.value,
                    path = path,
                    attributes = attributes,
                    sink = sink,
                )
            }

            is ProviderResult.Failure -> {
                parent
            }
        }
    }

    private fun observedBelow(
        parentRef: NodeRef,
        path: Path,
        attributes: FileAttributes,
        sink: MutableList<FileEvent>?,
    ): ProviderResult<EntryFacts> {
        val events = mutableListOf<FileEvent>()
        val facts = snapshot.locked {
            recordedBelow(parent = resolve(parentRef), path = path, attributes = attributes, events = events)
        }
        delivered(events, sink)
        return facts?.let { found -> ProviderResult.Success(found) } ?: ProviderResult.Failure(FileFailure.NotFound)
    }

    suspend fun listed(
        path: Path,
        entries: List<DirectoryEntry>,
        isIgnored: (List<String>) -> Boolean,
        sink: MutableList<FileEvent>? = null,
    ): ProviderResult<List<EntryFacts>> {
        val refused = entries.count { entry -> !Names.isName(entry.name) }
        telemetry.refusedNames(path.scheme, refused)
        val directory = materialise(path)
        val ref = directory.getOrNull() ?: return directory as ProviderResult.Failure
        val events = mutableListOf<FileEvent>()
        val facts = snapshot.locked {
            listedBelow(
                id = resolve(ref),
                entries = entries,
                isIgnored = { name -> isIgnored(path.segments + name) },
                events = events,
            )
        }
        delivered(events, sink)
        return facts?.let { found -> ProviderResult.Success(found) } ?: ProviderResult.Failure(FileFailure.NotFound)
    }

    suspend fun materialise(path: Path): ProviderResult<NodeRef> {
        val known = snapshot.locked {
            val id = find(path)
            ref(id).takeIf { id != NodeTable.NONE }
        }
        if (known != null) return ProviderResult.Success(known)
        return discovered(path)
    }

    private suspend fun discovered(path: Path): ProviderResult<NodeRef> = when (val attributes = attributesOf(path)) {
        is ProviderResult.Success -> observed(path, attributes.value).map { facts -> facts.ref }
        is ProviderResult.Failure -> attributes
    }

    private suspend fun attributesOf(path: Path): ProviderResult<FileAttributes> {
        val operations = operations()
        return when (val located = operations.located(path, operation = null)) {
            is ProviderResult.Success -> {
                operations.within(located.value, Duration.ZERO) { target ->
                    target.provider.attributes(target.relative)
                }
            }

            is ProviderResult.Failure -> {
                located
            }
        }
    }

    private fun rootFacts(path: Path): ProviderResult<EntryFacts> {
        val facts = snapshot.locked { entryAt(find(path)) }
        return facts?.let { found -> ProviderResult.Success(found) } ?: ProviderResult.Failure(FileFailure.NotMounted)
    }

    private fun delivered(events: List<FileEvent>, sink: MutableList<FileEvent>?) {
        sink?.addAll(events)
        if (sink == null) publish(events, ChangeOrigin.External)
    }

    private fun SnapshotWriter.recordedBelow(
        parent: Int,
        path: Path,
        attributes: FileAttributes,
        events: MutableList<FileEvent>,
    ): EntryFacts? {
        if (parent == NodeTable.NONE) return null
        return entryOf(recordAt(writer = this, parent = parent, path = path, attributes = attributes, events = events))
    }

    private fun SnapshotWriter.listedBelow(
        id: Int,
        entries: List<DirectoryEntry>,
        isIgnored: (String) -> Boolean,
        events: MutableList<FileEvent>,
    ): List<EntryFacts>? {
        if (id == NodeTable.NONE) return null
        applyListing(directory = id, entries = entries, isIgnored = isIgnored, events = events)
        return entriesBelow(id)
    }

    private fun parentOf(path: Path): Path = path.parent ?: Path.root(path.scheme)

    private fun nodeParent(path: Path): Path? {
        val isDriveRoot = path.layers.size == 1 && path.outer.depth == 1
        return path.parent ?: Path.root(path.scheme).takeIf { isDriveRoot }
    }

    private fun recordAt(
        writer: SnapshotWriter,
        parent: Int,
        path: Path,
        attributes: FileAttributes,
        events: MutableList<FileEvent>,
    ): Int {
        val name = path.innermost.name ?: return writer.recordLayer(parent, attributes, events)
        return writer.record(parent = parent, name = name, attributes = attributes, events = events)
    }
}
