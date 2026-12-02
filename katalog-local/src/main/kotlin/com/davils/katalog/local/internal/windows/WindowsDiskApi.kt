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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.internal.binding.NativeHandle
import com.davils.katalog.local.internal.host.DirectoryNode
import com.davils.katalog.local.internal.host.DiskApi
import com.davils.katalog.local.internal.host.FileNode
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LinkTargets
import com.davils.katalog.local.internal.host.NameRules
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.OpenMode
import com.davils.katalog.local.internal.host.done
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.map
import com.davils.katalog.local.internal.host.then
import com.davils.katalog.local.internal.host.use
import com.davils.kore.core.annotation.DavilsInternal
import java.nio.ByteBuffer

internal class WindowsDiskApi(
    private val calls: WindowsCalls,
    private val roots: (HostPath, Boolean) -> HostResult<Unit>,
) : DiskApi {
    private val api = calls.api
    private val userSid: HostResult<String> by lazy { calls.userSid() }

    override val style: PathStyle = PathStyle.Windows

    override val isCreatingBeneath: Boolean = true

    override fun createRoot(path: HostPath, isOwnerOnly: Boolean): HostResult<Unit> = roots(path, isOwnerOnly)

    override fun openRoot(path: HostPath): HostResult<DirectoryNode> {
        val text = WideText.of(path.toExtendedText())
        val opened = calls.handleOf(api.openRoot(text.buffer, text.length))
        return opened.then { handle -> directoryOf(handle, rootFinalPath = null) }
    }

    override fun attributes(parent: DirectoryNode, name: String): HostResult<NodeAttributes> {
        val owned = opened(parent, name, Requests.attributesWithOwner)
        val isDenied = (owned as? HostResult.Failed)?.failure == HostFailure.AccessDenied
        if (isDenied) return opened(parent, name, Requests.attributes).then { handle -> handle.use(calls::attributes) }
        return owned.then { handle -> handle.use(calls::ownedAttributes) }
    }

    override fun openDirectory(parent: DirectoryNode, name: String): HostResult<DirectoryNode> {
        val opened = opened(parent, name, Requests.directory)
        return opened.then { handle -> directoryOf(handle, (parent as WindowsDirectory).rootFinalPath) }
    }

    override fun openFile(
        parent: DirectoryNode,
        name: String,
        mode: OpenMode,
        isOwnerOnly: Boolean,
    ): HostResult<FileNode> {
        val descriptor = descriptorOf(isOwnerOnly && mode.isCreating, isDirectory = false)
        val opened = descriptor.then { security ->
            opened(
                parent = parent,
                name = name,
                request = Requests.file(mode),
                descriptor = security,
            )
        }
        return opened.then { handle -> fileOf(handle) }
    }

    override fun createDirectory(parent: DirectoryNode, name: String, isOwnerOnly: Boolean): HostResult<Unit> {
        val descriptor = descriptorOf(isOwnerOnly, isDirectory = true)
        val opened = descriptor.then { security ->
            opened(
                parent = parent,
                name = name,
                request = Requests.newDirectory,
                descriptor = security,
            )
        }
        return opened.map { handle -> handle.close() }
    }

    override fun createLink(parent: DirectoryNode, name: String, target: String): HostResult<Unit> {
        val isRelative = LinkTargets.parse(target, style, driveText = "")?.rootText == null
        val record = ReparseRecords.encode(target, isRelative) ?: return HostFailure.InvalidArgument.failed()
        val opened = opened(parent, name, Requests.newLink)
        return opened.then { handle -> handle.use { created -> linked(created, record) } }
    }

    override fun readLink(parent: DirectoryNode, name: String): HostResult<String> {
        val opened = opened(parent, name, Requests.attributes)
        return opened.then { handle -> handle.use(::targetOf) }
    }

    override fun delete(parent: DirectoryNode, name: String, kind: NodeKind): HostResult<Unit> {
        val opened = opened(parent, name, Requests.removal(kind))
        return opened.then { handle -> handle.use { removed -> calls.unitOf(api.dispose(removed.value)) } }
    }

    override fun rename(
        parent: DirectoryNode,
        name: String,
        target: DirectoryNode,
        targetName: String,
    ): HostResult<Unit> {
        val opened = opened(parent, name, Requests.removal(NodeKind.SymbolicLink))
        val targetHandle = (target as WindowsDirectory).handle
        return opened.then { handle -> handle.use { moved -> renamed(moved, targetHandle, targetName) } }
    }

    override fun setPermissions(
        parent: DirectoryNode,
        name: String,
        permissions: Set<HostPermission>,
    ): HostResult<Unit> {
        val opened = opened(parent, name, Requests.attributesWritable)
        return opened.then { handle ->
            handle.use { changed ->
                readOnlySet(
                    changed,
                    HostPermission.OwnerWrite !in permissions,
                )
            }
        }
    }

    private fun linked(created: NativeHandle, record: ByteBuffer): HostResult<Unit> {
        val written = calls.unitOf(api.writeReparse(created.value, record, record.capacity()))
        if (written is HostResult.Failed) api.dispose(created.value)
        return written
    }

    private fun targetOf(link: NativeHandle): HostResult<String> {
        val buffer = ByteBuffer.allocateDirect(ReparseRecords.MAX_SIZE)
        val result = api.readReparse(link.value, buffer, ReparseRecords.MAX_SIZE)
        return calls.unitOf(result).then { decodedTarget(buffer, result.value.toInt()) }
    }

    private fun decodedTarget(buffer: ByteBuffer, length: Int): HostResult<String> {
        val target = ReparseRecords.decode(buffer, length) ?: return HostFailure.WrongKind.failed()
        return HostResult.Ok(target)
    }

    private fun renamed(moved: NativeHandle, target: NativeHandle, targetName: String): HostResult<Unit> {
        val wide = WideText.of(targetName)
        val result = api.rename(
            handle = moved.value,
            targetParent = target.value,
            name = wide.buffer,
            nameLength = wide.length,
            replaces = true,
        )
        return calls.unitOf(result)
    }

    private fun readOnlySet(changed: NativeHandle, isReadOnly: Boolean): HostResult<Unit> {
        val stat = calls.stat(changed)
        return stat.then { found -> calls.unitOf(api.setAttributes(changed.value, found.withReadOnly(isReadOnly))) }
    }

    private fun opened(
        parent: DirectoryNode,
        name: String,
        request: OpenRequest,
        descriptor: String? = null,
    ): HostResult<NativeHandle> {
        val isSingleName = HostPath.problemOfName(name, style) == null
        if (!isSingleName) return HostFailure.InvalidName.failed()
        return calls.opened(
            parent = (parent as WindowsDirectory).handle,
            name = name,
            request = request,
            descriptor = descriptor,
        )
    }

    private fun descriptorOf(isOwnerOnly: Boolean, isDirectory: Boolean): HostResult<String?> {
        if (!isOwnerOnly) return HostResult.Ok(null)
        return userSid.then { sid -> sddlOf(sid, isDirectory) }
    }

    private fun sddlOf(sid: String, isDirectory: Boolean): HostResult<String?> {
        val descriptor = OwnerOnlyDescriptor.of(sid, isDirectory) ?: return HostFailure.AccessDenied.failed()
        return HostResult.Ok(descriptor)
    }

    private fun directoryOf(handle: NativeHandle, rootFinalPath: String?): HostResult<DirectoryNode> {
        val stat = calls.stat(handle)
        val directory = stat.then { found ->
            kindIs(
                actual = found.kind,
                expected = NodeKind.Directory,
                failure = HostFailure.Confinement,
            )
        }
        val path = directory.then { calls.finalPath(handle) }
        val confined = path.then { final -> confined(path = final, root = rootFinalPath ?: final) }
        if (confined is HostResult.Failed) handle.close()
        return confined.map { (final, root) ->
            WindowsDirectory(
                calls = calls,
                handle = handle,
                finalPath = final,
                rootFinalPath = root,
            )
        }
    }

    private fun kindIs(actual: NodeKind, expected: NodeKind, failure: HostFailure): HostResult<Unit> {
        if (actual != expected) return failure.failed()
        return done
    }

    private fun confined(path: String, root: String): HostResult<Pair<String, String>> {
        val folded = NameRules.fold(path)
        val rootFolded = NameRules.fold(root).trimEnd('\\')
        val isInside = folded == rootFolded || folded.startsWith(rootFolded + '\\')
        return HostResult.Ok(path to root).takeIf { isInside } ?: HostFailure.Confinement.failed()
    }

    private fun fileOf(handle: NativeHandle): HostResult<FileNode> {
        val stat = calls.stat(handle)
        val checked = stat.then { found ->
            kindIs(
                actual = found.kind,
                expected = NodeKind.File,
                failure = HostFailure.WrongKind,
            )
        }
        if (checked is HostResult.Failed) handle.close()
        return checked.map { WindowsFile(calls, handle) }
    }
}
