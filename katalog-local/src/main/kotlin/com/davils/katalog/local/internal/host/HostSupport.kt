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

package com.davils.katalog.local.internal.host

import com.davils.katalog.local.Durability
import com.davils.katalog.local.LocalLimits
import java.nio.ByteBuffer

internal class HostSupport(
    private val disk: DiskApi,
    private val root: DirectoryNode,
    private val options: HostOptions,
    private val staging: StagingNames,
) {
    private val style = disk.style

    fun kindOf(leaf: Located, expected: NodeKind): HostResult<Unit> =
        disk.attributes(leaf.directory, leaf.name).then { attributes -> kindMatch(attributes.kind, expected) }

    fun appendable(leaf: Located): HostResult<FileNode> {
        val kind = disk.attributes(leaf.directory, leaf.name).valueOrNull()?.kind
        if (kind != null && kind != NodeKind.File) return HostFailure.WrongKind.failed()
        return disk.openFile(
            parent = leaf.directory,
            name = leaf.name,
            mode = OpenMode.Append,
            isOwnerOnly = options.isOwnerOnly,
        )
    }

    fun absent(leaf: Located): HostResult<Unit> = when (val existing = disk.attributes(leaf.directory, leaf.name)) {
        is HostResult.Ok -> HostFailure.AlreadyExists.failed()
        is HostResult.Failed -> done.takeIf { existing.failure == HostFailure.NotFound } ?: existing
    }

    fun claimOf(leaf: Located, isNew: Boolean): HostResult<StagedWrite.Claim?> {
        if (!isNew) return HostResult.Ok(null)
        val opened = disk.openFile(
            parent = leaf.directory,
            name = leaf.name,
            mode = OpenMode.CreateNew,
            isOwnerOnly = true,
        )
        return opened.map { file -> file.use { created -> StagedWrite.Claim(created.identity() ?: identityOf(leaf)) } }
    }

    private fun identityOf(leaf: Located): NodeIdentity? {
        val attributes = disk.attributes(leaf.directory, leaf.name)
        return attributes.valueOrNull()?.identity
    }

    fun synced(directory: DirectoryNode): HostResult<Unit> {
        if (options.durability == Durability.Fast) return done
        return directory.sync()
    }

    fun created(leaf: Located, kind: NodeKind, create: (DirectoryNode, String) -> HostResult<Unit>): HostResult<Unit> {
        if (disk.isCreatingBeneath) return create(leaf.directory, leaf.name).then { synced(leaf.directory) }
        val name = staging.next()
        val placed = create(root, name).then { stagedAs(name, kind) }
        val free = placed.then { absent(leaf) }
        val moved = free.then {
            disk.rename(
                parent = root,
                name = name,
                target = leaf.directory,
                targetName = leaf.name,
            )
        }
        if (moved is HostResult.Failed) disk.delete(root, name, kind)
        return moved.then { synced(leaf.directory) }.then { synced(root) }
    }

    fun moved(source: Located, target: Located, replaces: Boolean): HostResult<Unit> {
        val existing = disk.attributes(target.directory, target.name)
        val allowed = disk
            .attributes(source.directory, source.name)
            .then { attributes -> moveAllowed(attributes.kind, existing, replaces) }
        val renamed = allowed.then {
            disk.rename(
                parent = source.directory,
                name = source.name,
                target = target.directory,
                targetName = target.name,
            )
        }
        return renamed.then { synced(target.directory) }.then { synced(source.directory) }
    }

    fun notLink(kind: NodeKind): HostResult<Unit> {
        if (kind == NodeKind.SymbolicLink) return HostFailure.WrongKind.failed()
        return done
    }

    fun listed(directory: DirectoryNode): HostResult<DirectoryListing> =
        directory.names(LocalLimits.MAX_DIRECTORY_ENTRIES).map { found -> listingOf(directory, found) }

    fun swept(directory: DirectoryNode, names: List<String>): Int {
        val expiry = options.nowMillis() - options.stagingGrace.inWholeMilliseconds
        return names.filter(StagingNames::isStaging).count { name -> isSwept(directory, name, expiry) }
    }

    fun readFully(file: FileNode, offset: Long, length: Int): HostResult<ByteArray> =
        filled(file, offset, ByteBuffer.allocate(length))

    private fun kindMatch(actual: NodeKind, expected: NodeKind): HostResult<Unit> {
        if (actual == expected) return done
        val isDirectoryForFile = expected == NodeKind.File && actual == NodeKind.Directory
        val failure = HostFailure.NotDirectory.takeIf { expected == NodeKind.Directory }
            ?: HostFailure.IsDirectory.takeIf { isDirectoryForFile }
            ?: HostFailure.WrongKind
        return failure.failed()
    }

    private fun stagedAs(name: String, kind: NodeKind): HostResult<Unit> {
        val attributes = disk.attributes(root, name).valueOrNull()
        return done.takeIf { attributes?.kind == kind } ?: HostFailure.Confinement.failed()
    }

    private fun moveAllowed(kind: NodeKind, existing: HostResult<NodeAttributes>, replaces: Boolean): HostResult<Unit> =
        when (existing) {
            is HostResult.Ok -> replaceAllowed(kind, existing.value, replaces)
            is HostResult.Failed -> done.takeIf { existing.failure == HostFailure.NotFound } ?: existing
        }

    private fun replaceAllowed(kind: NodeKind, attributes: NodeAttributes, replaces: Boolean): HostResult<Unit> {
        val isDirectory = kind == NodeKind.Directory
        val isTargetDirectory = attributes.kind == NodeKind.Directory
        val refusal = HostFailure.AlreadyExists.takeIf { !replaces }
            ?: HostFailure.WrongKind.takeIf { attributes.kind == NodeKind.SymbolicLink }
            ?: HostFailure.NotDirectory.takeIf { isDirectory && !isTargetDirectory }
            ?: HostFailure.IsDirectory.takeIf { !isDirectory && isTargetDirectory }
        if (refusal == null) return done
        return refusal.failed()
    }

    private fun listingOf(directory: DirectoryNode, found: List<String>): DirectoryListing {
        swept(directory, found)
        val visible = found.filterNot(StagingNames::isStaging)
        val duplicates = NameRules.foldedDuplicates(visible, style)
        val accepted = visible.filter { name -> NameRules.isValid(name, style) && name !in duplicates }
        val entries = accepted.sorted().mapNotNull { name -> entryOf(directory, name) }
        return DirectoryListing(entries = entries, refused = visible.size - accepted.size)
    }

    private fun entryOf(directory: DirectoryNode, name: String): HostEntry? {
        val attributes = disk.attributes(directory, name).valueOrNull()
        return attributes?.let { found -> HostEntry(name, found) }
    }

    private fun isSwept(directory: DirectoryNode, name: String, expiry: Long): Boolean {
        val attributes = disk.attributes(directory, name).valueOrNull()
        val isStale = attributes != null && attributes.kind == NodeKind.File && attributes.modifiedMillis < expiry
        return isStale && disk.delete(directory, name, NodeKind.File) is HostResult.Ok
    }

    private tailrec fun filled(file: FileNode, offset: Long, buffer: ByteBuffer): HostResult<ByteArray> {
        val read = HostResult.Ok(END).takeIf { !buffer.hasRemaining() } ?: file.read(offset + buffer.position(), buffer)
        val count = read.valueOrNull()
        if (count == null || count < 0) return read.map { buffer.array().copyOf(buffer.position()) }
        return filled(file, offset, buffer)
    }

    private companion object {
        const val END: Int = -1
    }
}
