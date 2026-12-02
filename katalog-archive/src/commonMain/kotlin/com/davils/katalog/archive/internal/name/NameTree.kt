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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.archive.internal.name

import com.davils.katalog.archive.UnsafeEntryReason
import com.davils.katalog.archive.internal.zip.ZipEntry
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap

internal class NameTree {
    private val nodes: MutableList<ArchiveNode> = mutableListOf(
        ArchiveNode(id = ROOT, parent = ROOT, name = "", isDirectory = true),
    )
    private val keys: OrderedMap<NodeKey, ArchiveNode> = OrderedMap()

    val root: ArchiveNode get() = nodes[ROOT]

    fun offer(entry: ZipEntry): UnsafeEntryReason? {
        val path = entry.name.removeSuffix(SEPARATOR)
        val segments = path.split(SEPARATOR).map(::Segment)
        val found = walk(segments)
        val reason = segments.indices.firstNotNullOfOrNull { index ->
            found.getOrNull(index)?.let { node ->
                conflictOf(node = node, segment = segments[index], isLast = index == segments.lastIndex, entry = entry)
            }
        }
        if (reason == null) insert(segments, entry)
        return reason
    }

    fun node(segments: List<String>): ArchiveNode? =
        segments.fold(initial = root as ArchiveNode?) { current, segment -> current?.let { childOf(it, segment) } }

    private fun childOf(parent: ArchiveNode, segment: String): ArchiveNode? =
        keys[NodeKey(parent = parent.id, folded = Segment(segment).folded)]?.takeIf { node -> node.name == segment }

    private fun walk(segments: List<Segment>): List<ArchiveNode> {
        val found = mutableListOf<ArchiveNode>()
        var parent = ROOT
        for (segment in segments) {
            val node = keys[NodeKey(parent = parent, folded = segment.folded)] ?: break
            found += node
            parent = node.id
        }
        return found
    }

    private fun conflictOf(node: ArchiveNode, segment: Segment, isLast: Boolean, entry: ZipEntry): UnsafeEntryReason? {
        if (node.name != segment.text) return spellingConflict(node, segment)
        val isDirectory = !isLast || entry.isDirectory
        val isDuplicate = isLast && (!node.isDirectory || node.entry != null)
        return UnsafeEntryReason.FileDirectoryConflict.takeIf { node.isDirectory != isDirectory }
            ?: UnsafeEntryReason.Duplicate.takeIf { isDuplicate }
    }

    private fun spellingConflict(node: ArchiveNode, segment: Segment): UnsafeEntryReason =
        when (normalized(node.name) == segment.normalized) {
            true -> UnsafeEntryReason.NormalizationDuplicate
            false -> UnsafeEntryReason.CaseDuplicate
        }

    private fun insert(segments: List<Segment>, entry: ZipEntry) {
        var parent = root
        segments.forEachIndexed { index, segment ->
            val isLast = index == segments.lastIndex
            val key = NodeKey(parent = parent.id, folded = segment.folded)
            parent = keys.getOrPut(key) {
                val created = ArchiveNode(
                    id = nodes.size,
                    parent = parent.id,
                    name = segment.text,
                    isDirectory = !isLast || entry.isDirectory,
                )
                nodes += created
                parent.adopt(created)
                created
            }
        }
        parent.attach(entry)
    }

    private data class Segment(val text: String) {
        val normalized: String = normalized(text)
        val folded: String = normalized.uppercase().lowercase()
    }

    private companion object {
        private const val ROOT: Int = 0
        private const val SEPARATOR: String = "/"
    }
}
