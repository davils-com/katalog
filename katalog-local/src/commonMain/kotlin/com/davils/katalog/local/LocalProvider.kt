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
import com.davils.katalog.core.provider.map
import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.internal.disk.OpenResources
import com.davils.katalog.local.internal.disk.Session
import com.davils.katalog.local.internal.disk.Staging
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.katalog.local.internal.provider.LocalChanges
import com.davils.katalog.local.internal.provider.LocalDirectories
import com.davils.katalog.local.internal.provider.LocalLocks
import com.davils.katalog.local.internal.provider.LocalPlatform
import com.davils.katalog.local.internal.provider.LocalReads
import com.davils.katalog.local.internal.provider.LocalWatches
import com.davils.katalog.local.internal.provider.LocalWrites
import com.davils.kore.core.identity.generator.UuidV7Generator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

/**
 * The provider of a directory of the local disk, on the JVM and on Kotlin/Native for Linux, macOS and Windows.
 *
 * The provider works through the [Disk][com.davils.katalog.files.Disk] of `katalog-files`: every operation opens
 * the root and runs [confined][com.davils.katalog.files.DiskDirectory.confined] below it, so every name is resolved
 * relative to an open handle of the root and a directory swapped for a link while an operation runs never redirects
 * it. A link is followed only as [SymbolicLinkPolicy] allows: the provider reads it, resolves its target itself
 * against the root and refuses one that leaves the root with [FileFailure.ConfinementBreach]; every error of that
 * check refuses the operation. The provider runs only on a disk whose backend confines access below the root,
 * [FilesCapabilities.isAccessConfined][com.davils.katalog.files.FilesCapabilities.isAccessConfined]: the backends of
 * POSIX and Windows, natively and on the JVM with the native library of `katalog-files`, and `java.nio` of the JDK,
 * which the JVM falls back to without that library, on Linux and macOS through its `SecureDirectoryStream`. On
 * Windows the JDK resolves every path as text, so without the native library the provider refuses every operation
 * there with [FileFailure.Unsupported] and logs that once, as katalog 1.x did. How far the backend confines the
 * creation of entries as well tells
 * [FilesCapabilities.isConfined][com.davils.katalog.files.FilesCapabilities.isConfined]: under the JDK, directories
 * and links are created by path, and so are the steps of a move that does not overwrite, which links a file into place,
 * reserves the target of a directory before it renames the directory over it and creates a link anew, as `MoveOptions`
 * of `katalog-files` describes.
 *
 * A write of a whole file is staged next to its target in a file named by `ReservedNames.staging`, created for its
 * owner only on POSIX, flushed, renamed over the target and, under [Durability.Durable], followed by a flush of the
 * directory; a reader sees the old or the new content and never a part, a replaced file keeps its permissions and
 * [WriteMode.CreateNew] fails atomically on an existing file. A staging file left behind by a crash is hidden from
 * every listing and removed once it is older than the grace period of the configuration.
 *
 * Locks are locks of the operating system through the process-wide table of locks of `katalog-files`, keyed by the
 * identity of a file: they exclude other processes as well, and closing another channel of the process never
 * releases them. A wait for a lock polls and is bounded by its timeout; at most [LocalLimits.MAX_LOCKS] locks and
 * [LocalLimits.MAX_OPEN_STREAMS] readers, writers and append channels are open at once.
 *
 * The watch reports the changes the watcher of [WatcherPreference] sees and every change the provider makes itself.
 * When that watcher fails, for example once its tree passes [LocalLimits.MAX_WATCHED_DIRECTORIES] or its root is
 * deleted or moved away, or ends, the hints end with its failure or end as well, so that a file system restarts the
 * watch and lists the mount again. While the root is gone, a restart fails with [FileFailure.NotFound], until the file
 * system gives up or the same directory is back at its path.
 * The root is opened on the first call; a root that cannot be opened is reported by that call and tried again by the
 * next one. After [close], every call, every open append channel and every held lock answers
 * [FileFailure.Unavailable]. The calls of the operating system run in the coroutine context of the configuration; the
 * provider is safe to use from several threads. A provider is created by [localProvider].
 *
 * The provider logs to the child `local` of the logger of [LocalProviderConfiguration.logging]: the first fallback from
 * the native watcher to polling, a watcher that is opened, refused, fails or ends, the first lock of the operating
 * system that fails to release, the first refusal of a disk that does not confine access and the close of the
 * provider. It
 * never logs a path or a name of a file, and it never logs under a lock; a logger that throws is contained and counted
 * in [loggingFailures], but a `VirtualMachineError` or a cancellation of the logger is not contained, and a lock is
 * always released before its failure is logged.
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
    root: HostPath,
    platform: LocalPlatform,
) : WritableProvider,
    AppendableProvider,
    MovableProvider,
    WatchableProvider,
    LockableProvider,
    PermissionProvider,
    LinkProvider {
    private val log = LocalLog(configuration.logging)
    private val staging = Staging(
        uuids = UuidV7Generator,
        clock = configuration.clock,
        grace = configuration.stagingGrace,
    )
    private val session = Session(
        rootPath = root,
        configuration = configuration,
        platform = platform,
        staging = staging,
        log = log,
    )
    private val streams = OpenResources(LocalLimits.MAX_OPEN_STREAMS)
    private val locks = LocalLocks(log)
    private val directories = LocalDirectories(configuration.isOwnerOnly, configuration.durability)
    private val reads = LocalReads(staging, streams)
    private val writes = LocalWrites(
        staging = staging,
        directories = directories,
        resources = streams,
        isOwnerOnly = configuration.isOwnerOnly,
    )
    private val changes = LocalChanges(directories = directories, resources = streams, configuration = configuration)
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
     * @since 2.0.0
     */
    public val loggingFailures: Long get() = log.failureCount

    override suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes> =
        session.within(FileOperation.Read) { resolver ->
            ProviderResult.Success(changes.attributes(resolver.anyOf(path.segments, isFollowingLeaf = false)))
        }

    override suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>> =
        session.within(FileOperation.List) { resolver -> ProviderResult.Success(reads.listed(resolver, path.segments)) }

    override fun read(
        path: RelativePath,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> {
        val chunks = reads.chunks(
            session = session,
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
    ): ProviderResult<FileAttributes> = session.within(FileOperation.Write) { resolver ->
        val location = writes.written(
            resolver = resolver,
            names = path.segments,
            chunks = chunks,
            mode = mode,
            maxSize = maxSize,
        )
        touched(path)
        ProviderResult.Success(changes.attributes(location))
    }

    override suspend fun openAppend(path: RelativePath): ProviderResult<AppendChannel> =
        session.within(FileOperation.Write) { resolver ->
            val opened = changes.appender(resolver, path.segments)
            touched(path)
            ProviderResult.Success(opened)
        }

    override suspend fun createDirectory(path: RelativePath): ProviderResult<FileAttributes> =
        session.within(FileOperation.Create) { resolver ->
            directories.created(resolver, path.segments)
            touched(path)
            ProviderResult.Success(changes.attributes(resolver.anyOf(path.segments, isFollowingLeaf = false)))
        }

    override suspend fun delete(path: RelativePath): ProviderResult<Unit> = session.within(
        FileOperation.Delete,
    ) { resolver ->
        changes.deleted(resolver, path.segments)
        touched(path)
        ProviderResult.Success(Unit)
    }

    override suspend fun move(
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes> = session.within(FileOperation.Move) { resolver ->
        val moved = changes.moved(resolver = resolver, source = source, target = target, isOverwriting = isOverwriting)
        watches.hint(ProviderHint.Moved(from = source, to = target))
        ProviderResult.Success(changes.attributes(moved))
    }

    override suspend fun watch(): ProviderResult<Flow<ProviderHint>> =
        session.within(FileOperation.Watch) { resolver -> watches.start(resolver.root) }

    override suspend fun lock(path: RelativePath, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock> =
        session.within(FileOperation.Lock) { resolver ->
            locks.locked(resolver = resolver, names = path.segments, isShared = isShared, timeout = timeout)
        }

    override suspend fun permissions(path: RelativePath): ProviderResult<FilePermissions> =
        attributes(path).map { attributes -> attributes.permissions ?: FilePermissions.NONE }

    override suspend fun setPermissions(path: RelativePath, permissions: FilePermissions): ProviderResult<Unit> =
        session.within(FileOperation.Write) { resolver ->
            changes.permitted(resolver, path.segments, permissions)
            touched(path)
            ProviderResult.Success(Unit)
        }

    override suspend fun owner(path: RelativePath): ProviderResult<FileOwner> = session.within(
        FileOperation.Read,
    ) { resolver ->
        ProviderResult.Success(changes.owner(resolver, path.segments))
    }

    override suspend fun createSymbolicLink(link: RelativePath, target: String): ProviderResult<FileAttributes> =
        session.within(FileOperation.Create) { resolver ->
            val created = changes.linked(resolver, link.segments, target)
            touched(link)
            ProviderResult.Success(changes.attributes(created))
        }

    override suspend fun readLink(path: RelativePath): ProviderResult<String> = session.within(
        FileOperation.Read,
    ) { resolver ->
        ProviderResult.Success(changes.linkTarget(resolver, path.segments))
    }

    override suspend fun close() {
        val isClosing = session.close()
        streams.closeAll()
        locks.closeAll()
        if (isClosing) log.closed()
    }

    /**
     * Returns the configuration of the provider without its root.
     *
     * @return the provider as text.
     * @since 1.0.0
     */
    override fun toString(): String = "LocalProvider(isClosed=$isClosed, $configuration)"

    private fun touched(path: RelativePath) {
        watches.hint(ProviderHint.Touched(path))
    }
}
