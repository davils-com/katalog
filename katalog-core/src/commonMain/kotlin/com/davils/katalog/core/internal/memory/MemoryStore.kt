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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.katalog.core.internal.memory

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.memory.MemoryProviderConfiguration
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.core.provider.map
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.append
import kotlinx.io.bytestring.buildByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val CLOSED: String = "the memory provider was closed"

internal class MemoryStore(private val configuration: MemoryProviderConfiguration) {
    private val lock: Guard = guard()
    private val tree: MemoryTree = MemoryTree(configuration.clock, configuration.maxNodes, configuration.maxTotalBytes)
    private val closed: AtomicBoolean = AtomicBoolean(false)

    val hints: MemoryHints = MemoryHints(configuration.hintCapacity)

    val isClosed: Boolean get() = closed.load()

    val nodes: Int get() = lock.locked { tree.nodes }

    val bytes: Long get() = lock.locked { tree.bytes }

    fun close() {
        if (closed.compareAndSet(expectedValue = false, newValue = true)) hints.end()
    }

    fun <T> open(block: MemoryStore.() -> ProviderResult<T>): ProviderResult<T> {
        if (closed.load()) return ProviderResult.Failure(FileFailure.Unavailable(CLOSED))
        return lock.locked { block() }
    }

    fun <T> peek(block: MemoryTree.() -> T): T = lock.locked { tree.block() }

    inline fun <T> existing(path: RelativePath, block: (MemoryNode) -> ProviderResult<T>): ProviderResult<T> {
        val node = peek { node(path) } ?: return ProviderResult.Failure(FileFailure.NotFound)
        return block(node)
    }

    fun listing(node: MemoryNode): ProviderResult<List<DirectoryEntry>> {
        val directory = node as? MemoryNode.Directory
            ?: return ProviderResult.Failure(FileFailure.WrongKind(expected = FileKind.Directory, actual = node.kind))
        val visible = directory.entries.filterNot { (name, _) -> ReservedNames.isStaging(name) }
        return ProviderResult.Success(visible.map { (name, child) -> DirectoryEntry(name, child.attributes()) })
    }

    fun content(node: MemoryNode): ProviderResult<ByteString> {
        val file = node as? MemoryNode.File
            ?: return ProviderResult.Failure(FileFailure.WrongKind(expected = FileKind.File, actual = node.kind))
        return ProviderResult.Success(file.content)
    }

    fun kept(path: RelativePath, mode: WriteMode): ProviderResult<ByteString> {
        val existing = tree.node(path)
        val failure = FileFailure.Unsupported(FileOperation.Write).takeIf { path.isEmpty }
            ?: FileFailure.AlreadyExists.takeIf { mode == WriteMode.CreateNew && existing != null }
            ?: existing?.takeUnless { node -> node is MemoryNode.File }?.let { node -> wrongKind(node, FileKind.File) }
        val kept = (existing as? MemoryNode.File)?.run { content.takeIf { mode == WriteMode.Append } } ?: EMPTY
        return failure?.let { found -> ProviderResult.Failure(found) } ?: ProviderResult.Success(kept)
    }

    suspend fun collected(chunks: Flow<ByteString>, kept: ByteString, limit: Long): ProviderResult<ByteString> {
        var total = kept.size.toLong()
        val parts = mutableListOf(kept)
        val bounded = chunks.takeWhile { chunk ->
            total += chunk.size
            val isWithin = total <= limit
            if (isWithin) parts += chunk
            isWithin
        }
        bounded.collect { }
        val content = buildByteString { parts.forEach { part -> append(part) } }
        val exceeded = FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = total, allowed = limit)
        return ProviderResult.Failure(exceeded).takeIf { total > limit } ?: ProviderResult.Success(content)
    }

    fun committed(path: RelativePath, content: ByteString, mode: WriteMode): ProviderResult<FileAttributes> =
        kept(path, mode).flatMap { placed(path, MemoryNode.File(content, configuration.clock.now())) }

    fun openedForAppend(path: RelativePath): ProviderResult<Long> = kept(path, WriteMode.Append).flatMap {
        val existing = tree.node(path) as? MemoryNode.File
        existing?.let { file -> ProviderResult.Success(file.size) }
            ?: placed(path, MemoryNode.File(EMPTY, configuration.clock.now())).map { 0L }
    }

    fun appended(path: RelativePath, bytes: ByteString): ProviderResult<Long> {
        val node = tree.node(path)
        val total = (node?.size ?: 0L) + bytes.size
        val allowed = configuration.maxFileSize
        val notFile = node?.takeUnless { found -> found is MemoryNode.File }
        val tooLarge = FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = total, allowed = allowed)
        val failure = notFile?.let { found -> wrongKind(found, FileKind.File) } ?: tooLarge.takeIf { total > allowed }
        if (failure != null) return ProviderResult.Failure(failure)
        return (node as? MemoryNode.File)?.let { file -> grown(path, file, bytes) } ?: created(path, bytes)
    }

    fun placed(path: RelativePath, node: MemoryNode): ProviderResult<FileAttributes> {
        val existing = tree.node(path)
        if (existing != null && node !is MemoryNode.File) return ProviderResult.Failure(FileFailure.AlreadyExists)
        return slot(path, FileFailure.Unsupported(FileOperation.Write)).flatMap { slot ->
            val addedNodes = 1.takeIf { existing == null } ?: 0
            val full = tree.admits(addedNodes = addedNodes, addedBytes = node.size - (existing?.size ?: 0L))
            full?.let { refused -> ProviderResult.Failure(refused) } ?: stored(slot, path, node)
        }
    }

    fun directory(path: RelativePath): ProviderResult<FileAttributes> = tree.directoryAt(path).map { directory ->
        hints.touched(path)
        directory.attributes()
    }

    fun deleted(path: RelativePath): ProviderResult<Unit> = located(path, FileOperation.Delete).flatMap { found ->
        val isFilled = found.node is MemoryNode.Directory && !found.node.isEmpty
        ProviderResult.Failure(FileFailure.NotEmpty).takeIf { isFilled } ?: removed(found, path)
    }

    fun moved(source: RelativePath, target: RelativePath, isOverwriting: Boolean): ProviderResult<FileAttributes> =
        located(source, FileOperation.Move).flatMap { found ->
            val existing = tree.node(target)
            val failure = FileFailure.TargetInsideSource.takeIf { target.startsWith(source) }
                ?: FileFailure.AlreadyExists.takeIf { existing != null && !isOverwriting }
                ?: FileFailure.NotEmpty.takeIf { existing is MemoryNode.Directory && !existing.isEmpty }
            failure?.let { refused -> ProviderResult.Failure(refused) } ?: relocated(found, source, target)
        }

    fun permitted(path: RelativePath, permissions: FilePermissions): ProviderResult<Unit> = existing(path) { node ->
        node.permissions = permissions
        hints.touched(path)
        ProviderResult.Success(Unit)
    }

    private fun located(path: RelativePath, operation: FileOperation): ProviderResult<Located> {
        val name = path.name ?: return ProviderResult.Failure(FileFailure.Unsupported(operation))
        val parent = tree.node(path.parentOrRoot) as? MemoryNode.Directory
        val found = parent?.get(name)?.let { node -> Located(directory = parent, name = name, node = node) }
        return found?.let { located -> ProviderResult.Success(located) } ?: ProviderResult.Failure(FileFailure.NotFound)
    }

    private fun slot(path: RelativePath, emptyFailure: FileFailure): ProviderResult<Slot> {
        val name = path.name ?: return ProviderResult.Failure(emptyFailure)
        return tree.directoryFor(path).map { directory -> Slot(directory, name) }
    }

    private fun stored(slot: Slot, path: RelativePath, node: MemoryNode): ProviderResult<FileAttributes> {
        tree.put(slot.directory, slot.name, node)
        hints.touched(path)
        return ProviderResult.Success(node.attributes())
    }

    private fun removed(found: Located, path: RelativePath): ProviderResult<Unit> {
        tree.remove(directory = found.directory, name = found.name, node = found.node)
        hints.touched(path)
        return ProviderResult.Success(Unit)
    }

    private fun relocated(found: Located, source: RelativePath, target: RelativePath): ProviderResult<FileAttributes> {
        val node = found.node
        return slot(target, FileFailure.TargetInsideSource).map { (directory, name) ->
            tree.remove(directory = found.directory, name = found.name, node = node)
            tree.put(directory, name, node)
            hints.moved(from = source, to = target)
            node.attributes()
        }
    }

    private fun created(path: RelativePath, bytes: ByteString): ProviderResult<Long> {
        val placed = placed(path, MemoryNode.File(bytes, configuration.clock.now()))
        return placed.map { attributes -> attributes.size }
    }

    private fun grown(path: RelativePath, file: MemoryNode.File, bytes: ByteString): ProviderResult<Long> {
        val previous = file.size
        val full = tree.admits(addedNodes = 0, addedBytes = bytes.size.toLong())
        if (full != null) return ProviderResult.Failure(full)
        file.content = buildByteString {
            append(file.content)
            append(bytes)
        }
        file.modifiedAt = configuration.clock.now()
        tree.resized(previous = previous, current = file.size)
        hints.touched(path)
        return ProviderResult.Success(file.size)
    }

    private fun wrongKind(node: MemoryNode, expected: FileKind): FileFailure =
        FileFailure.WrongKind(expected = expected, actual = node.kind)

    private data class Slot(val directory: MemoryNode.Directory, val name: String)

    private data class Located(val directory: MemoryNode.Directory, val name: String, val node: MemoryNode)

    private companion object {
        val EMPTY: ByteString = ByteString()
    }
}
