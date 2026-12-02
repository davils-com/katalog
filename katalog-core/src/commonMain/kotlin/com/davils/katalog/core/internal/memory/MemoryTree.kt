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

package com.davils.katalog.core.internal.memory

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.flatMap
import kotlin.time.Clock

internal class MemoryTree(private val clock: Clock, private val maxNodes: Int, private val maxTotalBytes: Long) {
    val root: MemoryNode.Directory = MemoryNode.Directory(clock.now())

    var nodes: Int = 1
        private set

    var bytes: Long = 0L
        private set

    fun node(path: RelativePath): MemoryNode? =
        path.segments.fold<String, MemoryNode?>(root) { node, name -> (node as? MemoryNode.Directory)?.get(name) }

    fun directoryFor(path: RelativePath): ProviderResult<MemoryNode.Directory> = directoryAt(path.parentOrRoot)

    fun directoryAt(path: RelativePath): ProviderResult<MemoryNode.Directory> {
        val start: ProviderResult<MemoryNode.Directory> = ProviderResult.Success(root)
        return path.segments.fold(start) { reached, name -> reached.flatMap { directory -> into(directory, name) } }
    }

    fun admits(addedNodes: Int, addedBytes: Long): FileFailure? {
        val isFull = nodes + addedNodes > maxNodes || bytes + addedBytes > maxTotalBytes
        return FileFailure.Unavailable(FULL).takeIf { isFull }
    }

    fun put(directory: MemoryNode.Directory, name: String, node: MemoryNode) {
        directory[name]?.let { replaced -> forget(replaced) }
        directory.put(name, node)
        count(node)
        directory.modifiedAt = clock.now()
    }

    fun remove(directory: MemoryNode.Directory, name: String, node: MemoryNode) {
        directory.remove(name)
        forget(node)
        directory.modifiedAt = clock.now()
    }

    fun resized(previous: Long, current: Long) {
        bytes += current - previous
    }

    private fun into(directory: MemoryNode.Directory, name: String): ProviderResult<MemoryNode.Directory> {
        val next = directory[name] ?: created(
            directory,
            name,
        ) ?: return ProviderResult.Failure(FileFailure.Unavailable(FULL))
        val wrongKind = FileFailure.WrongKind(expected = FileKind.Directory, actual = next.kind)
        return (next as? MemoryNode.Directory)?.let { found ->
            ProviderResult.Success(
                found,
            )
        } ?: ProviderResult.Failure(wrongKind)
    }

    private fun created(parent: MemoryNode.Directory, name: String): MemoryNode? {
        if (admits(addedNodes = 1, addedBytes = 0L) != null) return null
        val directory = MemoryNode.Directory(clock.now())
        put(parent, name, directory)
        return directory
    }

    private fun count(node: MemoryNode) {
        nodes += 1
        bytes += node.size
        (node as? MemoryNode.Directory)?.run { entries.forEach { (_, child) -> count(child) } }
    }

    private fun forget(node: MemoryNode) {
        nodes -= 1
        bytes -= node.size
        (node as? MemoryNode.Directory)?.run { entries.forEach { (_, child) -> forget(child) } }
    }

    companion object {
        const val FULL: String = "the memory provider is full"
    }
}
