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

package com.davils.katalog.web

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.AppendableProvider
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.LockableProvider
import com.davils.katalog.core.provider.MovableProvider
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WatchableProvider
import com.davils.katalog.core.provider.WritableProvider
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.core.provider.map
import com.davils.katalog.web.internal.BrowserFailure
import com.davils.katalog.web.internal.BrowserResult
import com.davils.katalog.web.internal.Located
import com.davils.katalog.web.internal.LockMode
import com.davils.katalog.web.internal.LockNames
import com.davils.katalog.web.internal.OpfsAppendChannel
import com.davils.katalog.web.internal.OpfsCommits
import com.davils.katalog.web.internal.OpfsFailures
import com.davils.katalog.web.internal.OpfsFile
import com.davils.katalog.web.internal.OpfsHints
import com.davils.katalog.web.internal.OpfsLock
import com.davils.katalog.web.internal.OpfsMoves
import com.davils.katalog.web.internal.OpfsNames
import com.davils.katalog.web.internal.OpfsReads
import com.davils.katalog.web.internal.OpfsSeams
import com.davils.katalog.web.internal.OpfsTree
import com.davils.katalog.web.internal.OpfsWrites
import com.davils.katalog.web.internal.WriteRequest
import com.davils.katalog.web.internal.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

private const val LOCK: String = "lock:"
private const val APPEND: String = "append:"
private const val SEPARATOR: String = "/"

/**
 * A provider of a file system of Katalog that keeps its files in the origin private file system of the browser, below
 * the [root][OpfsProviderConfiguration.root] of its configuration.
 *
 * ```kotlin
 * val files = fileSystem(scope) {
 *     mount(Scheme.of("app")) { opfs(opfsProvider { root = RelativePath.parse("inventory") }) }
 * }
 * ```
 *
 * The provider reads, writes, creates and deletes; it moves, locks and watches:
 * - A write goes through `createWritable()`: the browser stages the content and swaps it in on `close()`, so readers
 *   see the old content or the new one, and a failed or cancelled write is aborted. A new file exists, empty, while
 *   its first write runs and is removed again if the write fails. The size of the file is held to the `maxSize` the
 *   file system hands, the content an append keeps included.
 * - A move uses `FileSystemHandle.move()` where the browser has it, and copies and deletes otherwise, which is not
 *   atomic; where neither works it is [FileFailure.Unsupported]. Overwriting deletes the target first.
 * - A lock is a Web Lock named after the namespace, the root and the path, shared by every tab of the origin; a
 *   timeout of zero tries once.
 * - A watch reports the own changes, the changes other tabs broadcast and, where the browser has a
 *   `FileSystemObserver`, the changes it observes; every change another context makes without either is found by the
 *   next refresh only.
 * - Reads go in ranges through `getFile()` and `slice()` and end with [FileFailure.Unavailable] if the file changes
 *   while it is read. A full quota of the origin is [FileFailure.LimitExceeded] with `FileLimit.StorageSpace`.
 *
 * Where the runtime has no origin private file system, such as on the JVM, on Kotlin/Native, under Node.js, in old
 * browsers and in some private windows, every call returns [FileFailure.Unavailable]; a mount of the provider still
 * attaches. The provider is safe to use from several coroutines; it never blocks a thread.
 *
 * @since 1.0.0
 */
public class OpfsProvider internal constructor(
    /**
     * The validated declaration of the provider.
     *
     * @since 1.0.0
     */
    public val configuration: OpfsProviderConfiguration,
    private val seams: OpfsSeams,
) : WritableProvider, AppendableProvider, MovableProvider, LockableProvider, WatchableProvider {
    private val tree: OpfsTree = OpfsTree(seams.backend, configuration.root)
    private val writes: OpfsWrites = OpfsWrites(tree)
    private val moves: OpfsMoves = OpfsMoves(tree)
    private val hints: OpfsHints = OpfsHints(configuration, seams)
    private val commits: OpfsCommits = OpfsCommits(
        tree = tree,
        locks = seams.locks,
        lockName = LockNames.of(namespace = configuration.namespace, resource = APPEND + configuration.root),
    )
    private val state: Guard = guard()
    private var isShut: Boolean = false

    /**
     * Whether [close] was called.
     *
     * @since 1.0.0
     */
    public val isClosed: Boolean get() = state.locked { isShut }

    override suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes> = open(path, NOT_FOUND) {
        val located = tree.locate(path).then { found -> tree.attributesOf(found) }
        OpfsFailures.provided(located, FileOperation.Read)
    }

    override suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>> = open(path, NOT_FOUND) {
        OpfsFailures.provided(tree.locate(path), FileOperation.List).flatMap { found ->
            when (found) {
                is Located.File -> ProviderResult.Failure(NOT_A_DIRECTORY)
                is Located.Directory -> OpfsFailures.provided(tree.entriesOf(found.handle), FileOperation.List)
            }
        }
    }

    override fun read(
        path: RelativePath,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> = flow {
        when (val file = open(path, NOT_FOUND) { fileAt(path) }) {
            is ProviderResult.Failure -> {
                emit(file)
            }

            is ProviderResult.Success -> {
                OpfsReads.emitRange(
                    collector = this,
                    file = file.value,
                    offset = offset,
                    length = length,
                    chunkSize = chunkSize,
                )
            }
        }
    }

    override suspend fun write(
        path: RelativePath,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<FileAttributes> = changing(path, UNSUPPORTED_WRITE, ProviderHint.Touched(path)) {
        writes.write(path, WriteRequest(chunks = chunks, mode = mode, maxSize = maxSize))
    }

    override suspend fun openAppend(path: RelativePath): ProviderResult<AppendChannel> =
        changing(path, UNSUPPORTED_WRITE, ProviderHint.Touched(path)) { appendable(path) }

    override suspend fun createDirectory(path: RelativePath): ProviderResult<FileAttributes> =
        changing(path, UNSUPPORTED_CREATE, ProviderHint.Touched(path)) {
            val created = tree.directoryAt(path, create = true).then { BrowserResult.Ok(OpfsTree.DIRECTORY) }
            OpfsFailures.provided(created, FileOperation.Create, NOT_A_DIRECTORY)
        }

    override suspend fun delete(path: RelativePath): ProviderResult<Unit> =
        changing(path, NOT_FOUND, ProviderHint.Touched(path)) {
            ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Delete)).takeIf { path.isEmpty }
                ?: deleted(path)
        }

    override suspend fun move(
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes> = changing(
        RelativePath.EMPTY,
        NOT_FOUND,
        ProviderHint.Moved(from = source, to = target),
    ) {
        moves.move(source = source, target = target, isOverwriting = isOverwriting)
    }

    override suspend fun lock(path: RelativePath, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock> =
        attributes(path).flatMap {
            val resource = LOCK + configuration.root + SEPARATOR + path
            val name = LockNames.of(namespace = configuration.namespace, resource = resource)
            name?.let { found -> acquired(name = found, isShared = isShared, timeout = timeout) }
                ?: ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Lock))
        }

    override suspend fun watch(): ProviderResult<Flow<ProviderHint>> = open(RelativePath.EMPTY, NOT_FOUND) {
        OpfsFailures.provided(tree.rootDirectory(), FileOperation.Watch).map { root -> hints.flowOf(root) }
    }

    /**
     * Reads how much of its quota the origin uses.
     *
     * @return the usage, or [FileFailure.Unavailable] where the browser has no storage manager or after [close].
     * @since 1.0.0
     */
    public suspend fun usage(): ProviderResult<OpfsUsage> = open(RelativePath.EMPTY, NOT_FOUND) {
        OpfsFailures.provided(seams.backend.estimate(), FileOperation.Read).map { [usage, quota] ->
            OpfsUsage(usedBytes = usage, quotaBytes = quota)
        }
    }

    /**
     * Asks the browser to keep the storage of the origin under pressure instead of evicting it, through
     * `navigator.storage.persist()`; the browser may ask the user or decide by its own heuristics.
     *
     * @return whether the storage is persistent now, or [FileFailure.Unavailable].
     * @since 1.0.0
     */
    public suspend fun requestPersistence(): ProviderResult<Boolean> = open(RelativePath.EMPTY, NOT_FOUND) {
        OpfsFailures.provided(seams.backend.persist(), FileOperation.Write)
    }

    /**
     * Tells whether the browser keeps the storage of the origin under pressure, through
     * `navigator.storage.persisted()`.
     *
     * @return whether the storage is persistent, or [FileFailure.Unavailable].
     * @since 1.0.0
     */
    public suspend fun isPersisted(): ProviderResult<Boolean> = open(RelativePath.EMPTY, NOT_FOUND) {
        OpfsFailures.provided(seams.backend.isPersisted(), FileOperation.Read)
    }

    override suspend fun close() {
        state.locked { isShut = true }
        hints.close()
    }

    override fun toString(): String = "OpfsProvider(configuration=$configuration, isClosed=$isClosed)"

    private suspend fun fileAt(path: RelativePath): ProviderResult<OpfsFile> =
        OpfsFailures.provided(tree.locate(path), FileOperation.Read).flatMap { found ->
            when (found) {
                is Located.File -> ProviderResult.Success(found.handle)
                is Located.Directory -> ProviderResult.Failure(NOT_A_FILE)
            }
        }

    private suspend fun appendable(path: RelativePath): ProviderResult<AppendChannel> {
        val name = path.name ?: return UNSUPPORTED_WRITE
        val parent = OpfsFailures.provided(tree.parentOf(path, create = true), FileOperation.Write, NOT_A_DIRECTORY)
        val file = parent.flatMap { directory ->
            OpfsFailures.provided(directory.file(name = name, create = true), FileOperation.Write, NOT_A_FILE)
        }
        return file.flatMap { found ->
            OpfsFailures.provided(found.facts(), FileOperation.Write).map { facts ->
                OpfsAppendChannel(file = found, commits = commits, opened = facts.size) { !isClosed }
            }
        }
    }

    private suspend fun deleted(path: RelativePath): ProviderResult<Unit> =
        OpfsFailures.provided(tree.locate(path), FileOperation.Delete).flatMap { found ->
            val parent = when (found) {
                is Located.File -> found.parent
                is Located.Directory -> found.parent
            }
            val removed = parent?.remove(name = found.name, recursive = false) ?: BrowserResult.UNAVAILABLE
            OpfsFailures.provided(removed, FileOperation.Delete)
        }

    private suspend fun acquired(name: String, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock> {
        val mode = LockMode.Shared.takeIf { isShared } ?: LockMode.Exclusive
        val isWaiting = timeout.isPositive()
        val acquired = when (isWaiting) {
            true -> withTimeoutOrNull(timeout) { seams.locks.acquire(name = name, mode = mode, wait = true) }
            false -> seams.locks.acquire(name = name, mode = mode, wait = false)
        }
        val held = acquired ?: BrowserResult.Failed(BrowserFailure.Busy)
        return OpfsFailures.provided(held, FileOperation.Lock).map { lock -> OpfsLock(isShared, lock) }
    }

    private fun isNamed(path: RelativePath): Boolean = path.segments.all(OpfsNames::isValid)

    private inline fun <T> open(
        path: RelativePath,
        refusal: ProviderResult.Failure,
        block: () -> ProviderResult<T>,
    ): ProviderResult<T> {
        val failure = CLOSED.takeIf { isClosed } ?: refusal.takeUnless { isNamed(path) }
        return failure ?: block()
    }

    private inline fun <T> changing(
        path: RelativePath,
        refusal: ProviderResult.Failure,
        hint: ProviderHint,
        block: () -> ProviderResult<T>,
    ): ProviderResult<T> {
        val result = open(path, refusal, block)
        if (result is ProviderResult.Success) hints.publish(hint)
        return result
    }

    private companion object {
        val CLOSED: ProviderResult.Failure = ProviderResult.Failure(OpfsFailures.closed)
        val NOT_FOUND: ProviderResult.Failure = ProviderResult.Failure(FileFailure.NotFound)
        val NOT_A_FILE: FileFailure = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
        val NOT_A_DIRECTORY: FileFailure = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
        val UNSUPPORTED_WRITE: ProviderResult.Failure = ProviderResult.Failure(
            FileFailure.Unsupported(FileOperation.Write),
        )
        val UNSUPPORTED_CREATE: ProviderResult.Failure =
            ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Create))
    }
}
