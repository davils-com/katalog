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

package com.davils.katalog.core.internal.snapshot

import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.internal.grammar.Names
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ReservedNames
import kotlin.time.Instant

internal class SnapshotWriter(
    private val table: NodeTable,
    private val pruning: SnapshotPruning,
    private val sequence: SequenceCounter,
) {
    private val roots: MutableMap<Scheme, Int> = mutableMapOf()
    private val schemes: MutableMap<Int, Scheme> = mutableMapOf()

    var isChanged: Boolean = false

    fun attach(scheme: Scheme, folding: CaseSensitivity) {
        val id = table.allocate(
            parent = NodeTable.NONE,
            name = scheme.value,
            folding = folding,
            attributes = PLACEHOLDER,
            stamp = sequence.next(),
        )
        table.setFlag(id = id, flag = NodeFlags.MOUNT_ROOT, isSet = true)
        roots[scheme] = id
        schemes[id] = scheme
        isChanged = true
    }

    fun detach(scheme: Scheme, events: MutableList<FileEvent>) {
        val id = roots.getValue(scheme)
        roots.remove(scheme)
        removeBelow(id, events)
        schemes.remove(id)
        table.release(id)
        isChanged = true
    }

    fun rootRefs(): List<NodeRef> = roots.values.map { id -> table.ref(id) }

    fun find(path: Path): Int {
        var id = roots[path.scheme] ?: NodeTable.NONE
        path.layers.forEachIndexed { index, layer ->
            if (index > 0 && id != NodeTable.NONE) id = table.layers[id]
            layer.segments.forEach { name -> id = table.childNamed(id, name) }
        }
        return table.touched(id)
    }

    fun ref(id: Int): NodeRef = table.ref(id)

    fun resolve(ref: NodeRef): Int = table.resolve(ref)

    fun pathOf(id: Int): Path {
        val layers = ArrayDeque<List<String>>()
        var names = ArrayDeque<String>()
        var current = id
        while (!table.hasFlag(id = current, flag = NodeFlags.MOUNT_ROOT)) {
            val isLayerRoot = table.hasFlag(id = current, flag = NodeFlags.LAYER_ROOT)
            if (isLayerRoot) layers.addFirst(names.toList())
            if (isLayerRoot) names = ArrayDeque()
            if (!isLayerRoot) names.addFirst(table.names[current])
            current = table.parents[current]
        }
        layers.addFirst(names.toList())
        return Path.trusted(schemes.getValue(current), layers.toList())
    }

    fun entryAt(id: Int): EntryFacts? = id.takeIf { table.isPresent(id) }?.let { present -> entryOf(present) }

    fun entriesBelow(id: Int): List<EntryFacts> = table.childrenOf(id).map { child -> entryOf(child) }

    fun entryOf(id: Int): EntryFacts = EntryFacts(
        ref = table.ref(id),
        path = pathOf(id),
        attributes = table.attributes[id],
        stamp = ModificationStamp(table.stamps[id]),
    )

    fun isDirectory(id: Int): Boolean = table.attributes[id].isDirectory

    fun stampOf(id: Int): Long = table.stamps[id]

    fun isLoaded(id: Int): Boolean = id != NodeTable.NONE && table.hasFlag(id = id, flag = NodeFlags.LOADED)

    fun record(parent: Int, name: String, attributes: FileAttributes, events: MutableList<FileEvent>): Int {
        val existing = table.childNamed(parent, name)
        if (existing != NodeTable.NONE) return update(existing, attributes, events)
        return created(parent = parent, name = name, attributes = attributes, events = events)
    }

    fun recordLayer(file: Int, attributes: FileAttributes, events: MutableList<FileEvent>): Int {
        val existing = table.layers[file]
        if (existing != NodeTable.NONE) return update(existing, attributes, events)
        val id = table.allocate(
            parent = file,
            name = "",
            folding = CaseSensitivity.Sensitive,
            attributes = attributes,
            stamp = sequence.next(),
        )
        table.setFlag(id = id, flag = NodeFlags.LAYER_ROOT, isSet = true)
        table.layers[file] = id
        isChanged = true
        return id
    }

    fun applyListing(
        directory: Int,
        entries: List<DirectoryEntry>,
        isIgnored: (String) -> Boolean,
        events: MutableList<FileEvent>,
    ): List<Int> {
        val accepted = entries.filter { entry -> Names.isName(entry.name) && !ReservedNames.isStaging(entry.name) }
        val ids = accepted.map { entry ->
            record(
                parent = directory,
                name = entry.name,
                attributes = entry.attributes,
                events = events,
            )
        }
        val kept = ids.toSet()
        val vanished = table.childrenOf(directory).filterNot { child -> child in kept }
        vanished.forEach { child -> remove(child, events) }
        val distinct = ids.distinct()
        table.setChildren(directory, distinct.toIntArray())
        table.setForgotten(directory, value = null)
        table.setFlag(id = directory, flag = NodeFlags.LOADED, isSet = true)
        distinct.forEach { id ->
            table.setFlag(
                id = id,
                flag = NodeFlags.IGNORED,
                isIgnored(table.names[id]),
            )
        }
        isChanged = true
        return distinct.filter { id -> isDirectory(id) && !table.hasFlag(id = id, flag = NodeFlags.IGNORED) }
    }

    fun remove(id: Int, events: MutableList<FileEvent>) {
        if (table.hasFlag(id = id, flag = NodeFlags.MOUNT_ROOT)) return removeBelow(id, events)
        val path = pathOf(id)
        removeBelow(id, events)
        val parent = table.parents[id]
        if (table.layers[parent] == id) table.layers[parent] = NodeTable.NONE
        table.removeChild(parent, id)
        table.release(id)
        events += FileEvent.Deleted(sequence.next(), path)
        isChanged = true
    }

    fun relocate(id: Int, parent: Int, name: String, events: MutableList<FileEvent>) {
        val source = pathOf(id)
        val occupant = table.childNamed(parent, name)
        if (occupant != NodeTable.NONE && occupant != id) remove(occupant, events)
        table.removeChild(table.parents[id], id)
        table.rename(id, parent, name)
        table.addChild(parent, id)
        events += FileEvent.Moved(sequence = sequence.next(), path = source, target = pathOf(id))
        isChanged = true
    }

    fun resynchronized(path: Path, events: MutableList<FileEvent>) {
        events += FileEvent.Resynchronized(sequence.next(), path, isRecursive = true)
    }

    fun update(id: Int, attributes: FileAttributes, events: MutableList<FileEvent>): Int {
        val previous = table.attributes[id]
        table.attributes[id] = attributes
        val change = Comparison.change(previous, attributes)
        announce(id = id, change = change, previousStamp = table.stamps[id], events = events)
        return id
    }

    private fun created(parent: Int, name: String, attributes: FileAttributes, events: MutableList<FileEvent>): Int {
        val folded = table.foldedBelow(parent, name)
        val forgotten = table.forgottenOf(parent)
        val remembered = forgotten?.recall(folded)
        val id = table.allocate(
            parent = parent,
            name = name,
            folding = table.foldings[parent],
            attributes = attributes,
            stamp = remembered?.stamp ?: sequence.next(),
        )
        table.addChild(parent, id)
        table.setForgotten(id, forgotten?.below(folded))
        isChanged = true
        val change = remembered?.let { known -> restored(known, attributes) } ?: RecordedChange.Created
        announce(id = id, change = change, previousStamp = remembered?.stamp ?: 0L, events = events)
        return id
    }

    private fun restored(remembered: Remembered, attributes: FileAttributes): RecordedChange =
        RecordedChange.Restored.takeIf {
            Comparison.hasSameContent(
                previous = remembered.attributes,
                current = attributes,
            )
        }
            ?: RecordedChange.ContentChanged

    private fun announce(id: Int, change: RecordedChange, previousStamp: Long, events: MutableList<FileEvent>) {
        val attributes = table.attributes[id]
        val event = when (change) {
            RecordedChange.Created -> FileEvent.Created(table.stamps[id], pathOf(id), attributes)
            RecordedChange.ContentChanged -> contentChanged(id, previousStamp)
            RecordedChange.AttributesChanged -> FileEvent.AttributesChanged(sequence.next(), pathOf(id), attributes)
            RecordedChange.Restored, RecordedChange.Unchanged -> null
        }
        if (event != null) events += event
        if (event != null) isChanged = true
    }

    private fun contentChanged(id: Int, previousStamp: Long): FileEvent {
        val stamp = sequence.next()
        table.stamps[id] = stamp
        if (!table.attributes[id].isDirectory) pruning.dropBelow(id)
        return FileEvent.ContentChanged(
            sequence = stamp,
            path = pathOf(id),
            previous = ModificationStamp(previousStamp),
            current = ModificationStamp(stamp),
        )
    }

    private fun removeBelow(id: Int, events: MutableList<FileEvent>) {
        val layer = table.layers[id]
        if (layer != NodeTable.NONE) remove(layer, events)
        val children = table.childrenOf(id).toList()
        children.forEach { child -> remove(child, events) }
        table.clearChildren(id)
    }

    companion object {
        val PLACEHOLDER: FileAttributes =
            FileAttributes(FileKind.Directory, size = 0L, modifiedAt = Instant.fromEpochMilliseconds(0L))
    }
}
