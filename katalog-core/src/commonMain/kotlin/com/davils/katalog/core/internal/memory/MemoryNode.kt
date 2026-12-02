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

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FilePermissions
import kotlinx.io.bytestring.ByteString
import kotlin.time.Instant

internal sealed class MemoryNode(val createdAt: Instant, var modifiedAt: Instant, var permissions: FilePermissions) {
    abstract val kind: FileKind

    open val size: Long get() = 0L

    open val linkTarget: String? get() = null

    fun attributes(): FileAttributes = FileAttributes(
        kind = kind,
        size = size,
        modifiedAt = modifiedAt,
        createdAt = createdAt,
        permissions = permissions,
        isReadOnly = permissions.isReadOnly,
        linkTarget = linkTarget,
    )

    class File(var content: ByteString, at: Instant) : MemoryNode(at, at, FilePermissions.DEFAULT_FILE) {
        override val kind: FileKind get() = FileKind.File

        override val size: Long get() = content.size.toLong()
    }

    class Directory(at: Instant) : MemoryNode(at, at, FilePermissions.DEFAULT_DIRECTORY) {
        private val names: MutableList<String> = mutableListOf()
        private val nodes: MutableList<MemoryNode> = mutableListOf()

        override val kind: FileKind get() = FileKind.Directory

        val entries: List<Pair<String, MemoryNode>> get() = names.zip(nodes)

        val isEmpty: Boolean get() = names.isEmpty()

        operator fun get(name: String): MemoryNode? = nodes.getOrNull(names.binarySearch(name))

        fun put(name: String, node: MemoryNode) {
            val index = names.binarySearch(name)
            if (index >= 0) {
                nodes[index] = node
                return
            }
            names.add(-index - 1, name)
            nodes.add(-index - 1, node)
        }

        fun remove(name: String) {
            val index = names.binarySearch(name)
            names.removeAt(index)
            nodes.removeAt(index)
        }
    }

    class Link(val target: String, at: Instant) : MemoryNode(at, at, FilePermissions.DEFAULT_FILE) {
        override val kind: FileKind get() = FileKind.SymbolicLink

        override val linkTarget: String get() = target
    }
}
