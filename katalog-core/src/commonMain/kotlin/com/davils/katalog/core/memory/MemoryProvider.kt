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

package com.davils.katalog.core.memory

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.internal.memory.MemoryAppendChannel
import com.davils.katalog.core.internal.memory.MemoryLock
import com.davils.katalog.core.internal.memory.MemoryLocks
import com.davils.katalog.core.internal.memory.MemoryNode
import com.davils.katalog.core.internal.memory.MemoryStore
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.AppendableProvider
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.LinkProvider
import com.davils.katalog.core.provider.LockableProvider
import com.davils.katalog.core.provider.MovableProvider
import com.davils.katalog.core.provider.PermissionProvider
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WatchableProvider
import com.davils.katalog.core.provider.WritableProvider
import com.davils.katalog.core.provider.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration

/**
 * A provider that keeps its entries in memory: every capability, no disk, and the same on the JVM, on Wasm and on
 * Kotlin/Native.
 *
 * It is bounded by its [configuration]: a write that would make a file larger than its `maxFileSize` or larger than
 * the `maxSize` the file system asks for fails with [FileFailure.LimitExceeded] after collecting at most that many
 * bytes, and a change that would pass `maxNodes` or `maxTotalBytes` fails with [FileFailure.Unavailable]. Writes are
 * atomic: the content is collected first and swapped in at once. Every call, reads included, answers
 * [FileFailure.Unavailable] after [close]. Listings are ordered by name.
 *
 * A memory provider is safe to use from several coroutines at once. Its seeding functions, such as [put], are meant
 * for tests and fixtures and keep every bound as well.
 *
 * @property configuration the bounds and the clock of the provider.
 * @since 1.0.0
 */
public class MemoryProvider internal constructor(public val configuration: MemoryProviderConfiguration) :
    WritableProvider,
    AppendableProvider,
    MovableProvider,
    WatchableProvider,
    LockableProvider,
    PermissionProvider,
    LinkProvider {
    private val store: MemoryStore = MemoryStore(configuration)
    private val locks: MemoryLocks = MemoryLocks()

    /**
     * Whether [close] was called.
     *
     * @since 1.0.0
     */
    public val isClosed: Boolean get() = store.isClosed

    /**
     * The number of entries, the root included.
     *
     * @since 1.0.0
     */
    public val size: Int get() = store.nodes

    /**
     * The number of bytes of all files together.
     *
     * @since 1.0.0
     */
    public val bytes: Long get() = store.bytes

    override suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes> = store.open {
        existing(path) { node -> ProviderResult.Success(node.attributes()) }
    }

    override suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>> = store.open {
        existing(path) { node -> listing(node) }
    }

    override fun read(
        path: RelativePath,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> = flow {
        when (val content = store.open { existing(path) { node -> content(node) } }) {
            is ProviderResult.Success -> emitChunks(content.value, ByteWindow(offset, length, chunkSize))
            is ProviderResult.Failure -> emit(content)
        }
    }

    override suspend fun write(
        path: RelativePath,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<FileAttributes> {
        val limit = minOf(a = maxSize, b = configuration.maxFileSize)
        val kept = store.open { kept(path, mode) }
        val content = when (kept) {
            is ProviderResult.Success -> store.collected(chunks, kept.value, limit)
            is ProviderResult.Failure -> kept
        }
        return when (content) {
            is ProviderResult.Success -> store.open { committed(path, content.value, mode) }
            is ProviderResult.Failure -> content
        }
    }

    override suspend fun createDirectory(path: RelativePath): ProviderResult<FileAttributes> =
        store.open { directory(path) }

    override suspend fun openAppend(path: RelativePath): ProviderResult<AppendChannel> =
        store.open { openedForAppend(path) }.map { size -> MemoryAppendChannel(store, path, size) }

    override suspend fun delete(path: RelativePath): ProviderResult<Unit> = store.open { deleted(path) }

    override suspend fun move(
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes> = store.open { moved(source, target, isOverwriting) }

    override suspend fun watch(): ProviderResult<Flow<ProviderHint>> = store.open { ProviderResult.Success(hints.flow) }

    override suspend fun lock(path: RelativePath, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock> {
        val present = store.open { existing(path) { node -> ProviderResult.Success(node) } }
        val isAcquired = present is ProviderResult.Success && locks.acquire(path, isShared, timeout)
        val held = MemoryLock(path, isShared, locks).takeIf { isAcquired }
        return held?.let { found -> ProviderResult.Success(found) }
            ?: present as? ProviderResult.Failure
            ?: ProviderResult.Failure(FileFailure.Locked)
    }

    override suspend fun permissions(path: RelativePath): ProviderResult<FilePermissions> = store.open {
        existing(path) { node -> ProviderResult.Success(node.permissions) }
    }

    override suspend fun setPermissions(path: RelativePath, permissions: FilePermissions): ProviderResult<Unit> =
        store.open { permitted(path, permissions) }

    override suspend fun owner(path: RelativePath): ProviderResult<FileOwner> = store.open {
        existing(path) { ProviderResult.Success(configuration.owner) }
    }

    override suspend fun createSymbolicLink(link: RelativePath, target: String): ProviderResult<FileAttributes> =
        store.open { placed(link, MemoryNode.Link(target, configuration.clock.now())) }

    override suspend fun readLink(path: RelativePath): ProviderResult<String> = store.open {
        existing(path) { node ->
            (node as? MemoryNode.Link)?.let { found -> ProviderResult.Success(found.target) }
                ?: ProviderResult.Failure(FileFailure.WrongKind(expected = FileKind.SymbolicLink, actual = node.kind))
        }
    }

    override suspend fun close() {
        store.close()
    }

    /**
     * Puts [bytes] into the file at [path], creating the directories above it; for tests and fixtures.
     *
     * @param path the relative path, such as `docs/readme.md`.
     * @param bytes the content.
     * @return the attributes of the file, or why it was refused.
     * @throws IllegalArgumentException if [path] is no relative path.
     * @since 1.0.0
     */
    public fun put(path: String, bytes: ByteString): ProviderResult<FileAttributes> {
        val relative = RelativePath.parse(path)
        val size = bytes.size.toLong()
        val tooLarge = FileFailure.LimitExceeded(
            limit = FileLimit.FileSize,
            actual = size,
            allowed = configuration.maxFileSize,
        )
        if (size > configuration.maxFileSize) return ProviderResult.Failure(tooLarge)
        return store.open { committed(relative, bytes, WriteMode.Replace) }
    }

    /**
     * Puts [text] as UTF-8 into the file at [path], creating the directories above it; for tests and fixtures.
     *
     * @param path the relative path.
     * @param text the content.
     * @return the attributes of the file, or why it was refused.
     * @throws IllegalArgumentException if [path] is no relative path.
     * @since 1.0.0
     */
    public fun put(path: String, text: String): ProviderResult<FileAttributes> = put(path, text.encodeToByteString())

    /**
     * Creates the directory at [path] and the directories above it; for tests and fixtures.
     *
     * @param path the relative path.
     * @return the attributes of the directory, or why it was refused.
     * @throws IllegalArgumentException if [path] is no relative path.
     * @since 1.0.0
     */
    public fun directory(path: String): ProviderResult<FileAttributes> {
        val relative = RelativePath.parse(path)
        return store.open { directory(relative) }
    }

    /**
     * Returns the content of the file at [path], or `null` if there is no file.
     *
     * @param path the relative path.
     * @return the content, or `null`.
     * @throws IllegalArgumentException if [path] is no relative path.
     * @since 1.0.0
     */
    public fun contentOf(path: String): ByteString? {
        val relative = RelativePath.parse(path)
        return store.peek { (node(relative) as? MemoryNode.File)?.content }
    }

    /**
     * Returns the content of the file at [path] as UTF-8, or `null` if there is no file.
     *
     * @param path the relative path.
     * @return the text, or `null`.
     * @throws IllegalArgumentException if [path] is no relative path.
     * @since 1.0.0
     */
    public fun textOf(path: String): String? = contentOf(path)?.decodeToString()

    /**
     * Tells whether an entry is at [path].
     *
     * @param path the relative path.
     * @return `true` if an entry is there.
     * @throws IllegalArgumentException if [path] is no relative path.
     * @since 1.0.0
     */
    public fun exists(path: String): Boolean {
        val relative = RelativePath.parse(path)
        return store.peek { node(relative) != null }
    }

    /**
     * Tells every watcher that the provider lost track below [path], as a provider of a disk does after an overflow;
     * for tests. The file system lists [path] again and emits only the differences it finds, as
     * [ProviderHint.Resync] describes.
     *
     * @param path the relative path; the root by default.
     * @param isRecursive whether everything below [path] is concerned; `true` by default.
     * @throws IllegalArgumentException if [path] is no relative path.
     * @since 1.0.0
     */
    public fun resync(path: String = "", isRecursive: Boolean = true) {
        store.hints.resync(RelativePath.parse(path), isRecursive)
    }

    /**
     * Returns the provider with its size and whether it is closed.
     *
     * @return the provider.
     * @since 1.0.0
     */
    override fun toString(): String = "MemoryProvider(size=$size, bytes=$bytes, isClosed=$isClosed)"

    private suspend fun FlowCollector<ProviderResult<ByteString>>.emitChunks(content: ByteString, window: ByteWindow) {
        val start = window.offset.coerceIn(minimumValue = 0L, maximumValue = content.size.toLong()).toInt()
        val remaining = content.size - start
        val length = window.length?.run { coerceIn(minimumValue = 0L, maximumValue = remaining.toLong()).toInt() }
        val end = start + (length ?: remaining)
        var position = start
        while (position < end) {
            val next = minOf(a = end, b = position + window.chunkSize)
            emit(ProviderResult.Success(content.substring(startIndex = position, endIndex = next)))
            position = next
        }
    }

    private data class ByteWindow(val offset: Long, val length: Long?, val chunkSize: Int)
}
