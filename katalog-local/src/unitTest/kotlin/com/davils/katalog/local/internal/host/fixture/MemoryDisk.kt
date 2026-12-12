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
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.internal.host.DirectoryNode
import com.davils.katalog.local.internal.host.DiskApi
import com.davils.katalog.local.internal.host.FileNode
import com.davils.katalog.local.internal.host.HeldLock
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.OpenMode
import com.davils.katalog.local.internal.host.done
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.then
import java.nio.ByteBuffer

private const val END_OF_FILE: Int = -1

internal class MemoryDisk(
    override val style: PathStyle = PathStyle.Posix,
    override val isCreatingBeneath: Boolean = true,
) : MemoryTree(), DiskApi {
    private val failures = ArrayList<Planned>()
    private val hooks = ArrayList<Pair<DiskCall, (String) -> Unit>>()

    val calls: MutableList<Pair<DiskCall, String>> = ArrayList()
    var openHandles: Int = 0
        private set
    var isIdentifyingFiles: Boolean = false

    fun fail(call: DiskCall, failure: HostFailure, name: String? = null, times: Int = 1) {
        failures.add(Planned(call = call, name = name, failure = failure, times = times))
    }

    fun before(call: DiskCall, hook: (String) -> Unit) {
        hooks.add(call to hook)
    }

    fun count(call: DiskCall): Int = calls.count { [made, _] -> made == call }

    override fun createRoot(path: HostPath, isOwnerOnly: Boolean): HostResult<Unit> = checked(
        DiskCall.CreateRoot,
        path.toString(),
    ) {
        root(path).permissions = HostPermission.directory(isOwnerOnly)
        done
    }

    override fun openRoot(path: HostPath): HostResult<DirectoryNode> = checked(DiskCall.OpenRoot, path.toString()) {
        rootOrNull(path)?.let { node ->
            HostResult.Ok(
                handleOf(node, isRoot = true),
            )
        } ?: HostFailure.NotFound.failed()
    }

    override fun attributes(parent: DirectoryNode, name: String): HostResult<NodeAttributes> = checked(
        DiskCall.Attributes,
        name,
    ) { childOf(parent, name)?.let { node -> HostResult.Ok(attributesOf(node)) } ?: HostFailure.NotFound.failed() }

    override fun openDirectory(parent: DirectoryNode, name: String): HostResult<DirectoryNode> =
        checked(DiskCall.OpenDirectory, name) { directoryOf(childOf(parent, name)) }

    override fun openFile(
        parent: DirectoryNode,
        name: String,
        mode: OpenMode,
        isOwnerOnly: Boolean,
    ): HostResult<FileNode> = checked(DiskCall.OpenFile, name) {
        val directory = (parent as Handle).node
        val node = directory.children[name]
        node?.let { existing -> openedFile(existing, mode) }
            ?: createdFile(directory = directory, name = name, mode = mode, isOwnerOnly = isOwnerOnly)
    }

    override fun createDirectory(parent: DirectoryNode, name: String, isOwnerOnly: Boolean): HostResult<Unit> =
        checked(DiskCall.CreateDirectory, name) {
            creatable(parent as Handle, name).then {
                directory(parent.node, name).permissions = HostPermission.directory(isOwnerOnly)
                done
            }
        }

    override fun createLink(parent: DirectoryNode, name: String, target: String): HostResult<Unit> =
        checked(DiskCall.CreateLink, name) {
            creatable(parent as Handle, name).then {
                link(parent.node, name, target)
                done
            }
        }

    override fun readLink(parent: DirectoryNode, name: String): HostResult<String> = checked(DiskCall.ReadLink, name) {
        val node = childOf(parent, name)
        val target = (node as? MemoryNode.Link)?.target
        target?.let { found ->
            HostResult.Ok(found)
        } ?: (HostFailure.NotFound.takeIf { node == null } ?: HostFailure.WrongKind).failed()
    }

    override fun delete(parent: DirectoryNode, name: String, kind: NodeKind): HostResult<Unit> = checked(
        DiskCall.Delete,
        name,
    ) {
        val directory = (parent as Handle).node
        val node = directory.children[name]
        val isFull = node is MemoryNode.Directory && node.children.isNotEmpty()
        val refusal = HostFailure.NotFound.takeIf { node == null } ?: HostFailure.NotEmpty.takeIf { isFull }
        refusal?.failed() ?: removed(directory, name)
    }

    override fun rename(
        parent: DirectoryNode,
        name: String,
        target: DirectoryNode,
        targetName: String,
    ): HostResult<Unit> = checked(DiskCall.Rename, name) {
        val source = (parent as Handle).node
        val node = source.children.remove(name)
        node?.let { moved ->
            (target as Handle).node.children[targetName] = moved
            done
        } ?: HostFailure.NotFound.failed()
    }

    override fun setPermissions(
        parent: DirectoryNode,
        name: String,
        permissions: Set<HostPermission>,
    ): HostResult<Unit> = checked(DiskCall.SetPermissions, name) {
        val node = childOf(parent, name)
        val refusal =
            HostFailure.NotFound.takeIf { node == null } ?: HostFailure.Io.takeIf { node is MemoryNode.Link }
        refusal?.failed() ?: permitted(node, permissions)
    }

    private fun permitted(node: MemoryNode?, permissions: Set<HostPermission>): HostResult<Unit> {
        node?.permissions = permissions
        return done
    }

    private fun removed(directory: MemoryNode.Directory, name: String): HostResult<Unit> {
        directory.children.remove(name)
        return done
    }

    private fun creatable(handle: Handle, name: String): HostResult<Unit> {
        val refusal = HostFailure.Unsupported.takeIf { !isCreatingBeneath && !handle.isRoot }
            ?: HostFailure.AlreadyExists.takeIf { name in handle.node.children }
        return refusal?.failed() ?: done
    }

    private fun directoryOf(node: MemoryNode?): HostResult<DirectoryNode> {
        val refusal = HostFailure.NotFound.takeIf { node == null } ?: HostFailure.Io
        val directory = node as? MemoryNode.Directory ?: return refusal.failed()
        return HostResult.Ok(handleOf(directory, isRoot = false))
    }

    private fun openedFile(node: MemoryNode, mode: OpenMode): HostResult<FileNode> {
        val file = node as? MemoryNode.File
        val refusal = HostFailure.Io.takeIf { file == null } ?: HostFailure.AlreadyExists.takeIf { mode.isExclusive }
        if (refusal != null || file == null) return (refusal ?: HostFailure.Io).failed()
        openHandles += 1
        return HostResult.Ok(FileHandle(file))
    }

    private fun createdFile(
        directory: MemoryNode.Directory,
        name: String,
        mode: OpenMode,
        isOwnerOnly: Boolean,
    ): HostResult<FileNode> {
        if (!mode.isCreating) return HostFailure.NotFound.failed()
        val node = file(directory, name)
        node.permissions = HostPermission.file(isOwnerOnly)
        openHandles += 1
        return HostResult.Ok(FileHandle(node))
    }

    private fun childOf(parent: DirectoryNode, name: String): MemoryNode? = (parent as Handle).node.children[name]

    private fun handleOf(node: MemoryNode.Directory, isRoot: Boolean): Handle {
        openHandles += 1
        return Handle(node, isRoot)
    }

    private fun <T> checked(call: DiskCall, name: String, action: () -> HostResult<T>): HostResult<T> {
        calls.add(call to name)
        hooks.filter { [hooked, _] -> hooked == call }.forEach { [_, hook] -> hook(name) }
        val planned = failures.firstOrNull { plan -> plan.call == call && (plan.name == null || plan.name == name) }
        if (planned == null) return action()
        if (planned.used()) failures.remove(planned)
        return planned.failure.failed()
    }

    private class Planned(val call: DiskCall, val name: String?, val failure: HostFailure, private var times: Int) {
        fun used(): Boolean {
            times -= 1
            return times == 0
        }
    }

    inner class Handle(val node: MemoryNode.Directory, val isRoot: Boolean) : DirectoryNode {
        private var isClosed = false

        override fun names(limit: Int): HostResult<List<String>> = checked(DiskCall.Names, "") {
            val names = node.children.keys.toList()
            HostResult.Ok(names).takeIf { names.size <= limit } ?: HostFailure.TooLarge.failed()
        }

        override fun attributes(): HostResult<NodeAttributes> =
            checked(DiskCall.DirectoryAttributes, "") { HostResult.Ok(attributesOf(node)) }

        override fun sync(): HostResult<Unit> = checked(DiskCall.Sync, "") { done }

        override fun close() {
            if (isClosed) return
            isClosed = true
            openHandles -= 1
        }
    }

    inner class FileHandle(val node: MemoryNode.File) : FileNode {
        private var isClosed = false

        override fun read(position: Long, target: ByteBuffer): HostResult<Int> =
            checked(DiskCall.Read, "") { HostResult.Ok(copied(position, target)) }

        private fun copied(position: Long, target: ByteBuffer): Int {
            val available = node.content.size - position
            if (available <= 0) return END_OF_FILE
            val count = minOf(a = available.toInt(), b = target.remaining())
            target.put(node.content, position.toInt(), count)
            return count
        }

        override fun write(position: Long, source: ByteBuffer): HostResult<Int> = checked(DiskCall.Write, "") {
            val bytes = ByteArray(source.remaining())
            source.get(bytes)
            val end = position.toInt() + bytes.size
            val grown = node.content.copyOf(maxOf(a = end, b = node.content.size))
            bytes.copyInto(grown, position.toInt())
            node.content = grown
            node.modifiedMillis = now
            HostResult.Ok(bytes.size)
        }

        override fun append(source: ByteBuffer): HostResult<Int> = write(node.content.size.toLong(), source)

        override fun size(): HostResult<Long> = checked(DiskCall.Size, "") { HostResult.Ok(node.content.size.toLong()) }

        override fun force(): HostResult<Unit> = checked(DiskCall.Force, "") { done }

        override fun identity(): NodeIdentity? = node.identity.takeIf { isIdentifyingFiles }

        override fun tryLock(isShared: Boolean): HostResult<HeldLock?> = checked(DiskCall.TryLock, "") {
            val isFree = !node.isExclusive && (isShared || node.sharedHolders == 0)
            HostResult.Ok(acquired(isShared).takeIf { isFree })
        }

        private fun acquired(isShared: Boolean): HeldLock {
            if (isShared) node.sharedHolders += 1
            if (!isShared) node.isExclusive = true
            return HeldLock {
                release(isShared)
                checked(DiskCall.Unlock, "") { done }
            }
        }

        override fun close() {
            if (isClosed) return
            isClosed = true
            openHandles -= 1
        }

        private fun release(isShared: Boolean) {
            if (isShared) node.sharedHolders -= 1
            if (!isShared) node.isExclusive = false
        }
    }
}
