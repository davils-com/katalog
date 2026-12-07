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

package com.davils.katalog.local

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.WriteMode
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
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.core.provider.map
import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.LockMode
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.katalog.local.internal.provider.HostSession
import com.davils.katalog.local.internal.provider.LocalLock
import com.davils.katalog.local.internal.provider.LocalPlatform
import com.davils.katalog.local.internal.provider.LocalReads
import com.davils.katalog.local.internal.provider.LocalWatches
import com.davils.katalog.local.internal.provider.LocalWrites
import com.davils.katalog.local.internal.provider.ProviderConversions
import com.davils.katalog.local.internal.provider.ProviderFailures
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

/**
 * The provider of a directory of the local disk.
 *
 * Every path is resolved name by name from an open handle of the root, never as a text the operating system
 * resolves, so a directory swapped for a link while an operation runs never redirects it; a path that would leave
 * the root through a link is refused with [FileFailure.ConfinementBreach], and every error of that check refuses the
 * operation. A write of a whole file is staged next to its target in a file named by
 * `ReservedNames.staging`, created for its owner only, flushed, renamed over the target and, under
 * [Durability.Durable], followed by a flush of the directory; a reader sees the old or the new content and never a
 * part. An append and a write that creates a new file are staged the same way. A staging file left behind by a
 * crash is removed once it is older than the grace period of the configuration.
 *
 * Locks are locks of the operating system: they exclude other processes as well. Because POSIX releases every lock
 * a process holds on a file when any channel of that process on the file closes, all local providers of a process
 * share one table of locks that keeps exactly one channel per file, keyed by the identity of the file; this table
 * and the native library are the only state of the process the provider keeps. A wait for a lock polls and never
 * blocks a thread.
 *
 * The watch reports the changes of the operating system through the watcher of the configuration and every change
 * the provider makes itself. The root is opened on the first call; a root that cannot be opened is reported by that
 * call and tried again by the next one. After [close], every call answers [FileFailure.Unavailable]. The calls block
 * the thread of the coroutine context of the configuration while the disk works; the provider is safe to use from
 * several threads. A provider is created by [localProvider] and runs on the JVM only.
 *
 * The provider logs to the child `local` of the logger of [LocalProviderConfiguration.logging]: the first fallback from
 * the native watcher of macOS or Windows to the watcher of the JDK, a watcher that is opened, refused or stops, the
 * first lock of the operating system that fails to release and the close of the provider. It never logs a path or a
 * name of a file, and it never logs under a lock; a logger that throws is contained and counted in [loggingFailures],
 * but a `VirtualMachineError` or an `InterruptedException` of the logger is not contained, and a lock is always
 * released before its failure is logged.
 *
 * Paths of a `file:` scheme carry the drive or the share as their first name; a local provider serves the names
 * below its own root only, so a mount of the whole disk is a provider rooted at `/` on POSIX and one provider per
 * drive, each under a scheme of its own, on Windows.
 *
 * @property configuration the declaration the provider was built from.
 * @since 1.0.0
 */
public class LocalProvider internal constructor(
    public val configuration: LocalProviderConfiguration,
    private val root: HostPath,
    platform: LocalPlatform,
) : WritableProvider,
    AppendableProvider,
    MovableProvider,
    WatchableProvider,
    LockableProvider,
    PermissionProvider,
    LinkProvider {
    private val session = HostSession(root, configuration, platform)
    private val log = LocalLog(configuration.logging)
    private val watches = LocalWatches(
        platform = platform,
        preference = configuration.watcher,
        context = configuration.context,
        log = log,
    )

    /**
     * Whether [close] was called.
     *
     * @since 1.0.0
     */
    public val isClosed: Boolean get() = !session.isOpen

    /**
     * How often the logger of [LocalProviderConfiguration.logging] threw since the provider was created; a logger
     * that throws never changes an operation.
     *
     * @since 1.2.0
     */
    public val loggingFailures: Long get() = log.failureCount

    override suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes> =
        within(FileOperation.Read) { host -> LocalWrites.attributes(host, path.segments, FileOperation.Read) }

    override suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>> =
        within(FileOperation.List) { host -> LocalReads.listed(host, path.segments) }

    override fun read(
        path: RelativePath,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> {
        val chunks = LocalReads.chunks(
            opener = session::opened,
            names = path.segments,
            offset = offset,
            length = length,
            chunkSize = chunkSize,
        )
        return chunks.flowOn(configuration.context)
    }

    override suspend fun write(
        path: RelativePath,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<FileAttributes> = within(FileOperation.Write) { host ->
        val names = path.segments
        val written = LocalWrites
            .directories(host, names.dropLast(1))
            .flatMap { LocalWrites.write(host = host, names = names, chunks = chunks, mode = mode, maxSize = maxSize) }
        touched(path, written).flatMap { LocalWrites.attributes(host, names, FileOperation.Write) }
    }

    override suspend fun openAppend(path: RelativePath): ProviderResult<AppendChannel> =
        within(FileOperation.Write) { host ->
            val names = path.segments
            val root = ProviderFailures.failed<AppendChannel>(FileFailure.Unsupported(FileOperation.Write))
            val opened = root.takeIf { path.isEmpty } ?: LocalWrites
                .directories(host, names.dropLast(1))
                .flatMap { LocalWrites.appender(host, names, configuration.context) }
            touched(path, opened)
        }

    override suspend fun createDirectory(path: RelativePath): ProviderResult<FileAttributes> =
        within(FileOperation.Create) { host ->
            val created = touched(path, LocalWrites.directories(host, path.segments))
            created.flatMap { LocalWrites.attributes(host, path.segments, FileOperation.Create) }
        }

    override suspend fun delete(path: RelativePath): ProviderResult<Unit> = within(FileOperation.Delete) { host ->
        touched(path, ProviderFailures.resultOf(host.delete(path.segments), FileOperation.Delete))
    }

    override suspend fun move(
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes> = within(FileOperation.Move) { host ->
        val isInside = target.isEmpty || target.startsWith(source)
        val moved = ProviderFailures.failed<Unit>(FileFailure.TargetInsideSource).takeIf { isInside }
            ?: LocalWrites.directories(host, target.segments.dropLast(1)).flatMap {
                ProviderFailures.resultOf(
                    host.move(from = source.segments, to = target.segments, replaces = isOverwriting),
                    FileOperation.Move,
                )
            }
        if (moved is ProviderResult.Success) watches.hint(ProviderHint.Moved(from = source, to = target))
        moved.flatMap { LocalWrites.attributes(host, target.segments, FileOperation.Move) }
    }

    override suspend fun watch(): ProviderResult<Flow<ProviderHint>> =
        within(FileOperation.Watch) { host -> watches.start(host, root) }

    override suspend fun lock(path: RelativePath, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock> =
        within(FileOperation.Lock) { host ->
            val mode = LockMode.Shared.takeIf { isShared } ?: LockMode.Exclusive
            val locked = host.lock(path = path.segments, mode = mode, timeout = timeout, creates = false)
            ProviderFailures.resultOf(locked, FileOperation.Lock).map { lock -> LocalLock(lock, log) }
        }

    override suspend fun permissions(path: RelativePath): ProviderResult<FilePermissions> =
        attributes(path).map { attributes -> attributes.permissions ?: FilePermissions.NONE }

    override suspend fun setPermissions(path: RelativePath, permissions: FilePermissions): ProviderResult<Unit> =
        within(FileOperation.Write) { host ->
            val granted = ProviderConversions.hostPermissionsOf(permissions)
            touched(path, ProviderFailures.resultOf(host.setPermissions(path.segments, granted), FileOperation.Write))
        }

    override suspend fun owner(path: RelativePath): ProviderResult<FileOwner> = within(FileOperation.Read) { host ->
        ProviderFailures.resultOf(host.stat(path.segments, followsLinks = false), FileOperation.Read).flatMap { node ->
            node.owner?.let { user -> ProviderResult.Success(FileOwner(user, node.group)) }
                ?: ProviderFailures.failed(FileFailure.Unsupported(FileOperation.Read))
        }
    }

    override suspend fun createSymbolicLink(link: RelativePath, target: String): ProviderResult<FileAttributes> =
        within(FileOperation.Create) { host ->
            val names = link.segments
            val created = LocalWrites
                .directories(host, names.dropLast(1))
                .flatMap { ProviderFailures.resultOf(host.createLink(names, target), FileOperation.Create) }
            touched(link, created).flatMap { LocalWrites.attributes(host, names, FileOperation.Create) }
        }

    override suspend fun readLink(path: RelativePath): ProviderResult<String> = within(FileOperation.Read) { host ->
        when (val target = host.readLink(path.segments)) {
            is HostResult.Ok -> ProviderResult.Success(target.value)

            is HostResult.Failed -> ProviderFailures.failed(
                ProviderFailures.kinded(
                    host = host,
                    names = path.segments,
                    failure = target.failure,
                    operation = FileOperation.Read,
                    expected = FileKind.SymbolicLink,
                ),
            )
        }
    }

    override suspend fun close() {
        val isClosing = session.close()
        if (isClosing) log.closed()
    }

    /**
     * Returns the configuration of the provider without its root.
     *
     * @return the provider as text.
     * @since 1.0.0
     */
    override fun toString(): String = "LocalProvider(isClosed=$isClosed, $configuration)"

    private fun <T> touched(path: RelativePath, result: ProviderResult<T>): ProviderResult<T> {
        if (result is ProviderResult.Success) watches.hint(ProviderHint.Touched(path))
        return result
    }

    private suspend fun <T> within(
        operation: FileOperation,
        block: suspend (LocalHost) -> ProviderResult<T>,
    ): ProviderResult<T> = withContext(configuration.context) {
        when (val opened = session.opened()) {
            is HostResult.Ok -> block(opened.value)
            is HostResult.Failed -> ProviderFailures.failed(ProviderFailures.of(opened.failure, operation))
        }
    }
}
