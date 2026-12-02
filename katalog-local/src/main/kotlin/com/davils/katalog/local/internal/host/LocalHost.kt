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

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration

internal class LocalHost private constructor(
    private val disk: DiskApi,
    private val root: DirectoryNode,
    val rootPath: HostPath,
    private val options: HostOptions,
    private val locks: LockTable,
) : Releasable {
    private val resolver = Resolver(disk = disk, root = root, rootPath = rootPath, policy = options.links)
    private val staging = StagingNames(options.uuids)
    private val support = HostSupport(disk = disk, root = root, options = options, staging = staging)
    private val resources = OpenResources(LocalLimits.MAX_OPEN_STREAMS)
    private val closed = AtomicBoolean(false)
    private val style = disk.style

    val openResources: Int get() = resources.size

    fun stat(path: List<String>, followsLinks: Boolean = true): HostResult<NodeAttributes> =
        checked(path) { names -> attributesOf(names, followsLinks) }

    fun list(path: List<String>): HostResult<DirectoryListing> =
        checked(path) { names -> withDirectory(names, support::listed) }

    fun sweep(path: List<String>): HostResult<Int> = checked(path) { names ->
        withDirectory(names) { directory ->
            directory.names(LocalLimits.MAX_DIRECTORY_ENTRIES).map { found -> support.swept(directory, found) }
        }
    }

    fun read(path: List<String>, offset: Long, length: Int): HostResult<ByteArray> {
        val refusal = HostFailure.InvalidArgument.takeIf { offset < 0 || length < 0 }
            ?: HostFailure.TooLarge.takeIf { length > LocalLimits.MAX_READ_LENGTH }
        if (refusal != null) return refusal.failed()
        return checked(path) { names ->
            regularFile(names).then { file -> file.use { support.readFully(file, offset, length) } }
        }
    }

    fun openReader(path: List<String>): HostResult<HostReader> = checked(path) { names ->
        val opened = regularFile(names)
        opened.then { file -> resources.registered(HostReader(file) { reader -> resources.remove(reader) }) }
    }

    fun openAppender(path: List<String>): HostResult<HostAppender> = checked(path) { names ->
        val opened = parent(names) { leaf -> support.appendable(leaf) }
        opened.then { file -> resources.registered(HostAppender(file) { appender -> resources.remove(appender) }) }
    }

    fun stage(path: List<String>, maxBytes: Long, isNew: Boolean = false): HostResult<StagedWrite> =
        checked(path) { names ->
            nonEmpty(names) { resolver.parentOf(names).then { target -> staged(target, maxBytes, isNew) } }
        }

    fun write(path: List<String>, content: ByteArray): HostResult<Unit> {
        val staged = stage(path, content.size.toLong())
        return staged.then { write -> write.use { write.write(content).then { write.commit() } } }
    }

    fun move(from: List<String>, to: List<String>, replaces: Boolean): HostResult<Unit> {
        val refusal = HostFailure.Closed.takeIf { closed.get() }
            ?: NameRules.problemOf(from, style)
            ?: NameRules.problemOf(to, style)
            ?: HostFailure.Confinement.takeIf { from.isEmpty() || to.isEmpty() }
        if (refusal != null) return refusal.failed()
        return resolver.parentOf(from).then { source -> source.use { movedTo(source, to, replaces) } }
    }

    private fun movedTo(source: Located, to: List<String>, replaces: Boolean): HostResult<Unit> {
        val target = resolver.parentOf(to)
        return target.then { located -> located.use { support.moved(source, located, replaces) } }
    }

    fun delete(path: List<String>): HostResult<Unit> = checked(path) { names ->
        parent(names) { leaf ->
            val deleted = disk
                .attributes(leaf.directory, leaf.name)
                .then { attributes -> disk.delete(leaf.directory, leaf.name, attributes.kind) }
            deleted.then { support.synced(leaf.directory) }
        }
    }

    fun createDirectory(path: List<String>): HostResult<Unit> = checked(path) { names ->
        parent(names) { leaf ->
            support.absent(leaf).then {
                support.created(leaf, NodeKind.Directory) { directory, name ->
                    disk.createDirectory(directory, name, options.isOwnerOnly)
                }
            }
        }
    }

    fun createLink(path: List<String>, target: String): HostResult<Unit> {
        val isUsable = target.isNotEmpty() && target.length <= LocalLimits.MAX_LINK_TARGET_LENGTH && '\u0000' !in target
        if (!isUsable) return HostFailure.InvalidArgument.failed()
        return checked(path) { names ->
            parent(names) { leaf ->
                support.absent(leaf).then {
                    support.created(leaf, NodeKind.SymbolicLink) { directory, name ->
                        disk.createLink(directory, name, target)
                    }
                }
            }
        }
    }

    fun readLink(path: List<String>): HostResult<String> = checked(path) { names ->
        parent(names) { leaf ->
            support.kindOf(leaf, NodeKind.SymbolicLink).then { disk.readLink(leaf.directory, leaf.name) }
        }
    }

    fun setPermissions(path: List<String>, permissions: Set<HostPermission>): HostResult<Unit> =
        checked(path) { names ->
            located(names, followsLinks = true) { leaf ->
                val attributes = disk.attributes(leaf.directory, leaf.name)
                val changeable = attributes.then { found -> support.notLink(found.kind) }
                changeable.then { disk.setPermissions(leaf.directory, leaf.name, permissions) }
            }
        }

    suspend fun lock(path: List<String>, mode: LockMode, timeout: Duration, creates: Boolean): HostResult<HostLock> {
        val located = checked(path) { names -> nonEmpty(names) { resolver.leafOf(names) } }
        val leaf = located.valueOrNull() ?: return located as HostResult.Failed
        val request = LockRequest(
            disk = disk,
            parent = leaf.directory,
            name = leaf.name,
            mode = mode,
            timeout = timeout,
            isCreating = creates,
            isOwnerOnly = options.isOwnerOnly,
        )
        val acquired = leaf.use { locks.acquire(request) }
        return acquired.then { lock -> resources.registered(lock) }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        resources.closeAll()
        root.close()
    }

    private inline fun <T> checked(names: List<String>, block: (List<String>) -> HostResult<T>): HostResult<T> {
        val refusal = HostFailure.Closed.takeIf { closed.get() } ?: NameRules.problemOf(names, style)
        if (refusal != null) return refusal.failed()
        return block(names)
    }

    private inline fun <T> nonEmpty(names: List<String>, block: () -> HostResult<T>): HostResult<T> {
        if (names.isEmpty()) return HostFailure.Confinement.failed()
        return block()
    }

    private inline fun <T> parent(names: List<String>, block: (Located) -> HostResult<T>): HostResult<T> =
        nonEmpty(names) { resolver.parentOf(names).then { leaf -> leaf.use(block) } }

    private inline fun <T> located(
        names: List<String>,
        followsLinks: Boolean,
        block: (Located) -> HostResult<T>,
    ): HostResult<T> = nonEmpty(names) { resolver.resolved(names, followsLinks).then { leaf -> leaf.use(block) } }

    private fun attributesOf(names: List<String>, followsLinks: Boolean): HostResult<NodeAttributes> {
        if (names.isEmpty()) return root.attributes()
        return located(names, followsLinks) { leaf -> disk.attributes(leaf.directory, leaf.name) }
    }

    private fun <T> withDirectory(names: List<String>, block: (DirectoryNode) -> HostResult<T>): HostResult<T> {
        if (names.isEmpty()) return block(root)
        return located(names, followsLinks = true) { leaf ->
            val opened = support.kindOf(leaf, NodeKind.Directory).then { disk.openDirectory(leaf.directory, leaf.name) }
            opened.then { directory -> directory.use(block) }
        }
    }

    private fun regularFile(names: List<String>): HostResult<FileNode> = located(names, followsLinks = true) { leaf ->
        support
            .kindOf(leaf, NodeKind.File)
            .then {
                disk.openFile(
                    parent = leaf.directory,
                    name = leaf.name,
                    mode = OpenMode.Read,
                    isOwnerOnly = false,
                )
            }
    }

    private fun staged(target: Located, maxBytes: Long, isNew: Boolean): HostResult<StagedWrite> {
        val claimed = support.claimOf(target, isNew)
        val claim = claimed.valueOrNull()
        val existing = disk.attributes(target.directory, target.name)
        val name = staging.next()
        val isOwnerOnly = options.isOwnerOnly || style == PathStyle.Posix
        val opened = claimed
            .then { StagedWrite.replaceable(existing) }
            .then {
                disk.openFile(
                    parent = target.directory,
                    name = name,
                    mode = OpenMode.CreateNew,
                    isOwnerOnly = isOwnerOnly,
                )
            }
        if (opened !is HostResult.Ok) StagedWrite.released(disk, target, claim)
        if (opened !is HostResult.Ok) target.close()
        return opened.then { file ->
            val kept = existing.valueOrNull().takeIf { !isNew }
            val permissions = kept?.permissions ?: HostPermission.file(options.isOwnerOnly)
            val settings = StagedWrite.Settings(
                permissions = permissions,
                durability = options.durability,
                maxBytes = maxBytes,
                claim = claim,
            )
            val write = StagedWrite(
                disk = disk,
                target = target,
                stagingName = name,
                file = file,
                settings = settings,
            ) { finished -> resources.remove(finished) }
            resources.registered(write)
        }
    }

    companion object {
        fun open(disk: DiskApi, rootPath: HostPath, options: HostOptions, locks: LockTable): HostResult<LocalHost> {
            val refusal = HostFailure.InvalidArgument.takeIf { rootPath.style != disk.style }
            if (refusal != null) return refusal.failed()
            val opened = rootCreated(disk, rootPath, options).then { disk.openRoot(rootPath) }
            return opened.map { root ->
                LocalHost(disk = disk, root = root, rootPath = rootPath, options = options, locks = locks)
                    .apply { sweep(emptyList()) }
            }
        }

        private fun rootCreated(disk: DiskApi, rootPath: HostPath, options: HostOptions): HostResult<Unit> {
            if (!options.isCreatingRoot) return done
            return disk.createRoot(rootPath, options.isOwnerOnly)
        }
    }
}
