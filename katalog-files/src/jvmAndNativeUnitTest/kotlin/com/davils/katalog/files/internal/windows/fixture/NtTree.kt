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

package com.davils.katalog.files.internal.windows.fixture

import com.davils.katalog.files.internal.windows.NtConstants
import com.davils.katalog.files.internal.windows.NtErrors
import com.davils.katalog.files.internal.windows.NtRequest

private const val DRIVE: String = "C:\\"
private const val SEPARATOR: Char = '\\'
private const val PARENT: String = ".."
private const val MAX_HOPS: Int = 8
private const val HANDLE_BASE: Long = 1_000

internal open class NtTree {
    private var nextId: Long = 0
    private val failures = LinkedHashMap<String, Pair<Int, Long>>()
    protected val handles: MutableMap<Long, NtNode.Opened> = LinkedHashMap()

    val root: NtNode.Directory = NtNode.Directory(newId())
    val requests: MutableList<NtRequest> = ArrayList()
    val openedNames: MutableList<String> = ArrayList()
    val descriptors: MutableList<String> = ArrayList()
    val openHandles: Int get() = handles.size

    fun fail(operation: String, code: Int, after: Int = 0) {
        failures[operation] = after to -code.toLong()
    }

    fun directory(parent: NtNode.Directory, name: String): NtNode.Directory =
        attached(parent, name, NtNode.Directory(newId()))

    fun file(parent: NtNode.Directory, name: String, content: String = ""): NtNode.File {
        val node = attached(parent, name, NtNode.File(newId()))
        node.content = content.encodeToByteArray()
        return node
    }

    fun link(
        parent: NtNode.Directory,
        name: String,
        target: String,
        tag: Int = NtConstants.TAG_SYMLINK,
        isDirectory: Boolean = false,
    ): NtNode.Link = attached(
        parent,
        name,
        NtNode.Link(id = newId(), target = target, tag = tag, isDirectory = isDirectory),
    )

    fun device(parent: NtNode.Directory, name: String): NtNode.Device = attached(parent, name, NtNode.Device(newId()))

    fun pathOf(node: NtNode): String {
        val parent = node.parent ?: return DRIVE
        return pathOf(parent).trimEnd(SEPARATOR) + SEPARATOR + node.name
    }

    fun handleOf(node: NtNode, parent: NtNode.Directory?, name: String, access: Int): Long {
        val handle = HANDLE_BASE + newId()
        handles[handle] = NtNode.Opened(node = node, parent = parent, name = name, access = access)
        return handle
    }

    protected fun checked(operation: String, action: () -> Long): Long {
        val failure = failures.remove(operation) ?: return action()
        val [remaining, code] = failure
        if (remaining > 0) failures[operation] = remaining - 1 to code
        return code.takeIf { remaining == 0 } ?: action()
    }

    fun refused(vararg checks: Pair<Int, Boolean>): Long? =
        checks.firstOrNull { check -> check.second }?.let { check -> -check.first.toLong() }

    protected fun withNode(handle: Long, right: Int, action: (NtNode.Opened) -> Long): Long {
        val opened = handles[handle]
        val isAllowed = right == 0 || opened?.allows(right) == true
        val refusal = refused(
            NtErrors.ERROR_INVALID_HANDLE to (opened == null),
            NtErrors.ERROR_ACCESS_DENIED to !isAllowed,
        )
        return refusal ?: opened?.let(action) ?: -NtErrors.ERROR_INVALID_HANDLE.toLong()
    }

    protected fun withFile(handle: Long, right: Int, action: (NtNode.Opened, NtNode.File) -> Long): Long =
        withNode(handle, right) { opened ->
            val file = opened.node as? NtNode.File
            file?.let { found -> action(opened, found) } ?: -NtErrors.ERROR_INVALID_FUNCTION.toLong()
        }

    protected fun located(path: String): NtNode? {
        val isOnDrive = path.startsWith(DRIVE)
        return walked(root, namesOf(path), hops = 0).takeIf { isOnDrive }
    }

    fun resolved(link: NtNode.Link, from: NtNode.Directory?, hops: Int): NtNode? {
        val isAbsolute = link.target.startsWith(DRIVE)
        val start = root.takeIf { isAbsolute } ?: from
        return walked(start, namesOf(link.target), hops + 1).takeIf { hops < MAX_HOPS }
    }

    fun created(parent: NtNode.Directory, name: String, isDirectory: Boolean): NtNode =
        directory(parent, name).takeIf { isDirectory } ?: file(parent, name)

    protected fun <T : NtNode> attached(parent: NtNode.Directory, name: String, node: T): T {
        node.parent = parent
        node.name = name
        parent.children[name] = node
        return node
    }

    protected fun written(target: ByteArray, text: String): Long {
        val fitting = text.take(target.size / Char.SIZE_BYTES)
        NtBytes.text(target, 0, fitting)
        return text.length.toLong()
    }

    protected fun added(file: NtNode.File, lock: NtNode.Lock): Long {
        file.locks.add(lock)
        return 0
    }

    protected fun moved(opened: NtNode.Opened, target: NtNode.Directory, name: String): Long {
        detached(opened)
        attached(target, name, opened.node)
        return 0
    }

    protected fun hardLinked(node: NtNode, target: NtNode.Directory, name: String): Long {
        target.children[name] = node
        node.links += 1
        return 0
    }

    protected fun removed(opened: NtNode.Opened): Long {
        detached(opened)
        opened.node.links -= 1
        return 0
    }

    private fun walked(start: NtNode?, names: List<String>, hops: Int): NtNode? {
        val first = names.firstOrNull() ?: return start
        val directory = start as? NtNode.Directory
        val child = directory?.parent.takeIf { first == PARENT } ?: directory?.run { children[first] }
        val link = child as? NtNode.Link
        val next = child.takeIf { link == null } ?: link?.let { found -> resolved(found, directory, hops) }
        return walked(next, names.drop(1), hops)
    }

    private fun detached(opened: NtNode.Opened) {
        opened.parent?.run { children.remove(opened.name) }
    }

    private fun namesOf(path: String): List<String> {
        val relative = path.removePrefix(DRIVE)
        return relative.split(SEPARATOR).filter { name -> name.isNotEmpty() }
    }

    private fun newId(): Long {
        nextId += 1
        return nextId
    }
}
