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

package com.davils.katalog.local.internal.host.fixture

import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeKind

internal const val OWNER: String = "katalog"

internal open class MemoryTree {
    var owner: String? = OWNER

    private var nextId: Long = 0
    private val roots = LinkedHashMap<String, MemoryNode.Directory>()

    var now: Long = 0

    fun root(path: HostPath): MemoryNode.Directory = roots.getOrPut(path.toString()) { directoryNode() }

    fun directory(parent: MemoryNode.Directory, name: String): MemoryNode.Directory =
        directoryNode().also { node -> parent.children[name] = node }

    fun file(parent: MemoryNode.Directory, name: String, content: String = ""): MemoryNode.File =
        bytes(parent, name, content.encodeToByteArray())

    fun bytes(parent: MemoryNode.Directory, name: String, content: ByteArray): MemoryNode.File {
        val node = MemoryNode.File(++nextId, content)
        node.modifiedMillis = now
        parent.children[name] = node
        return node
    }

    fun link(parent: MemoryNode.Directory, name: String, target: String): MemoryNode.Link =
        MemoryNode.Link(++nextId, target).also { node -> parent.children[name] = node }

    fun device(parent: MemoryNode.Directory, name: String): MemoryNode.Device =
        MemoryNode.Device(++nextId).also { node -> parent.children[name] = node }

    protected fun rootOrNull(path: HostPath): MemoryNode.Directory? = roots[path.toString()]

    protected fun attributesOf(node: MemoryNode): NodeAttributes = NodeAttributes(
        kind = kindOf(node),
        size = sizeOf(node),
        modifiedMillis = node.modifiedMillis,
        permissions = node.permissions,
        identity = node.identity,
        owner = owner,
        group = owner,
    )

    private fun sizeOf(node: MemoryNode): Long {
        val file = node as? MemoryNode.File ?: return 0
        return file.content.size.toLong()
    }

    private fun directoryNode(): MemoryNode.Directory =
        MemoryNode.Directory(++nextId).also { node -> node.permissions = HostPermission.sharedDirectory }

    private fun kindOf(node: MemoryNode): NodeKind = when (node) {
        is MemoryNode.Directory -> NodeKind.Directory
        is MemoryNode.File -> NodeKind.File
        is MemoryNode.Link -> NodeKind.SymbolicLink
        is MemoryNode.Device -> NodeKind.Other
    }
}
