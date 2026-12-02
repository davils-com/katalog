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

package com.davils.katalog.local.internal.windows.fixture

import com.davils.katalog.local.internal.windows.WindowsConstants
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult

internal open class WindowsTree(val rootText: String) {
    private var nextId: Long = 0

    val root: WindowsNode.Directory = WindowsNode.Directory(newId())

    fun directory(parent: WindowsNode.Directory, name: String): WindowsNode.Directory =
        attached(parent, name, WindowsNode.Directory(newId()))

    fun file(parent: WindowsNode.Directory, name: String, content: String = ""): WindowsNode.File {
        val node = attached(parent, name, WindowsNode.File(newId()))
        node.content = content.encodeToByteArray()
        return node
    }

    fun link(
        parent: WindowsNode.Directory,
        name: String,
        target: String,
        tag: Int = WindowsBuffers.SYMLINK,
    ): WindowsNode.Link = attached(parent, name, WindowsNode.Link(newId(), target, tag))

    fun pathOf(node: WindowsNode): String {
        val parent = node.parent ?: return rootText
        return pathOf(parent) + '\\' + node.name
    }

    protected fun newId(): Long {
        nextId += 1
        return nextId
    }

    protected fun created(directory: WindowsNode.Directory, name: String, isDirectory: Boolean): WindowsNode =
        directory(directory, name).takeIf { isDirectory } ?: file(directory, name)

    protected fun <T : WindowsNode> attached(parent: WindowsNode.Directory, name: String, node: T): T {
        node.parent = parent
        node.name = name
        parent.children[name] = node
        return node
    }

    protected fun detached(node: WindowsNode) {
        val parent = node.parent ?: return
        parent.children.remove(node.name)
    }

    protected fun attributesOf(node: WindowsNode): Int {
        val kind = when (node) {
            is WindowsNode.Directory -> WindowsConstants.ATTRIBUTE_DIRECTORY
            is WindowsNode.File -> 0
            is WindowsNode.Link -> WindowsConstants.ATTRIBUTE_REPARSE_POINT
        }
        return kind or (WindowsConstants.ATTRIBUTE_READONLY.takeIf { node.isReadOnly } ?: 0)
    }

    protected fun sizeOf(node: WindowsNode): Long {
        val file = node as? WindowsNode.File ?: return 0
        return file.content.size.toLong()
    }

    protected fun moved(node: WindowsNode, target: WindowsNode.Directory, name: String): NativeResult {
        detached(node)
        attached(target, name, node)
        return NativeResult.success(0)
    }

    protected fun removed(node: WindowsNode): NativeResult {
        detached(node)
        return NativeResult.success(0)
    }

    protected fun locked(file: WindowsNode.File, isLocked: Boolean): NativeResult {
        file.isLocked = isLocked
        return NativeResult.success(0)
    }
}
