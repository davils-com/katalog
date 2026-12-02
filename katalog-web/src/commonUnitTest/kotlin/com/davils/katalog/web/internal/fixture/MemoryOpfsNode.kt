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

package com.davils.katalog.web.internal.fixture

internal sealed class MemoryOpfsNode {
    var parent: Directory? = null
    var name: String = ""

    abstract val isAttached: Boolean

    protected val isInParent: Boolean
        get() {
            val holder = parent ?: return false
            return holder.children[name] === this && holder.isAttached
        }

    internal class Directory(private val isRoot: Boolean = false) : MemoryOpfsNode() {
        val children: MutableMap<String, MemoryOpfsNode> = linkedMapOf()

        override val isAttached: Boolean
            get() = isRoot || isInParent

        fun attach(childName: String, child: MemoryOpfsNode) {
            child.parent?.run { children.remove(child.name) }
            child.parent = this
            child.name = childName
            children[childName] = child
        }

        fun bytes(): Long = children.values.sumOf { child ->
            (child as? File)?.run { content.size.toLong() } ?: (child as Directory).bytes()
        }
    }

    internal class File : MemoryOpfsNode() {
        var content: ByteArray = ByteArray(0)
        var lastModified: Long = 0

        override val isAttached: Boolean
            get() = isInParent
    }
}
