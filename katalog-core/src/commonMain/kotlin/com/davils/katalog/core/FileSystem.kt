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

package com.davils.katalog.core

import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileLock
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.file.getOrNull
import com.davils.katalog.core.internal.runtime.Appends
import com.davils.katalog.core.internal.runtime.ByteRange
import com.davils.katalog.core.internal.runtime.FileSystemRuntime
import com.davils.katalog.core.internal.runtime.LineReads
import com.davils.katalog.core.internal.runtime.Walks
import com.davils.katalog.core.internal.telemetry.OperationName
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.mount.Mount
import com.davils.katalog.core.mount.MountBuilder
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.ProviderResult
import com.davils.kollect.core.health.Health
import com.davils.kollect.core.health.HealthIndicator
import com.davils.kollect.core.health.ReasonCode
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * A virtual file system: mounts under schemes, each backed by a provider, with a snapshot of what it saw, change
 * events, access and ignore rules, limits and telemetry. Create one with [fileSystem].
 *
 * Every operation returns a [FileResult]: the expected failures, such as a missing file, a refused access or a
 * broken limit, are typed [FileFailure]s and never exceptions. Before an operation reaches a provider, the file system
 * checks that it is open, that a mount holds the scheme, the limits of the path, a read-only mount, reserved names and
 * the access rules, with the principal of Kore in the coroutine of the caller. Every call to a provider then runs
 * through the bulkhead and the timeout of its mount and inside the coroutine context of the caller; what a provider
 * throws is contained.
 *
 * A file system is safe to use from several coroutines at once. It holds no thread of its own; its refreshes and
 * watchers run in children of the scope it was created with, until [close].
 *
 * @since 1.0.0
 */
public class FileSystem internal constructor(
    /**
     * The declaration the file system was created with.
     *
     * @since 1.0.0
     */
    public val configuration: FileSystemConfiguration,
) : HealthIndicator {
    private val runtime: FileSystemRuntime = FileSystemRuntime(configuration)
    private val walks: Walks = Walks(runtime, configuration.walkParallelism)

    /**
     * What the file system has seen of its mounts.
     *
     * @since 1.0.0
     */
    public val snapshot: FileSnapshot = FileSnapshot(runtime.snapshot)

    /**
     * The mounts, ordered by their schemes.
     *
     * @since 1.0.0
     */
    public val mounts: List<Mount> get() = runtime.table.all.map { mount -> Mount(mount) }

    /**
     * Whether [close] was called.
     *
     * @since 1.0.0
     */
    public val isClosed: Boolean get() = runtime.isClosed

    /**
     * How often the logger of [FileSystemConfiguration.logging] threw since the file system was created, in the file
     * system and in the bulkheads and timeouts of its mounts; a logger that throws never changes an operation.
     *
     * @since 2.0.0
     */
    public val loggingFailures: Long get() = runtime.loggingFailures

    /**
     * A cold flow of every change batch, from the moment it is collected; a collector that falls more than
     * [FileSystemConfiguration.changeBuffer] batches behind misses batches and receives a batch of
     * [com.davils.katalog.core.event.FileEvent.Resynchronized] events for every mount first. The flow ends
     * when the file system is closed.
     *
     * @since 1.0.0
     */
    public val changes: Flow<FileChangeBatch> get() = runtime.publisher.subscribe({ batch -> batch }) {}

    internal val appends: Appends get() = runtime.appends

    internal val lineReads: LineReads get() = runtime.lineReads

    /**
     * Returns the mount [scheme], or `null` if none is attached.
     *
     * @param scheme the scheme.
     * @return the mount, or `null`.
     * @since 1.0.0
     */
    public fun mount(scheme: Scheme): Mount? = runtime.table[scheme]?.let { mount -> Mount(mount) }

    /**
     * Attaches the mount [scheme] that [block] declares; an archive mount opens its archive first.
     *
     * @param scheme the scheme, not attached yet.
     * @param block declares the mount.
     * @return the mount, or a failure at the root of [scheme]: [FileFailure.Unavailable] if the file system is
     * closed, the scheme is taken or [FileSystemLimits.MAX_MOUNTS] mounts are attached, or why its archive could not
     * be opened.
     * @throws com.davils.kore.core.validation.report.ValidationException if the declaration breaks a rule.
     * @since 1.0.0
     */
    public suspend fun mount(scheme: Scheme, block: MountBuilder.() -> Unit): FileResult<Mount> {
        val builder = MountBuilder(scheme)
        builder.block()
        return when (val attached = runtime.attach(builder.build())) {
            is FileResult.Success -> FileResult.Success(Mount(attached.value))
            is FileResult.Failure -> attached
        }
    }

    /**
     * Detaches the mount [scheme]: stops its watcher, closes its provider and removes its entries from the
     * snapshot, which reports them as deleted.
     *
     * @param scheme the scheme.
     * @return `true` if a mount was detached.
     * @since 1.0.0
     */
    public suspend fun unmount(scheme: Scheme): Boolean = runtime.detach(scheme)

    /**
     * Returns the attributes of the entry at [path] from its provider, without touching the snapshot.
     *
     * @param path the entry.
     * @return the attributes, or the failure.
     * @since 1.0.0
     */
    public suspend fun stat(path: Path): FileResult<FileAttributes> = runtime.mutations.stat(path)

    /**
     * Reads the attributes of the entry at [path] from its provider and records them in the snapshot, with the
     * directories above it.
     *
     * @param path the entry.
     * @return the entry as the snapshot holds it now, or the failure.
     * @since 1.0.0
     */
    public suspend fun entry(path: Path): FileResult<FileEntry> {
        val attributes = runtime.mutations.stat(path, operation = FileOperation.Read)
        val found = attributes.getOrNull() ?: return attributes as FileResult.Failure
        return when (val observed = runtime.changes.observed(path, found)) {
            is ProviderResult.Success -> FileResult.Success(FileEntry(runtime.snapshot, observed.value))
            is ProviderResult.Failure -> FileResult.Failure(path, observed.failure)
        }
    }

    /**
     * Lists the directory at [path] and records the listing in the snapshot, which reports what changed since it
     * last saw the directory.
     *
     * A listing of more than [FileLimits.maxEntries] entries fails with [FileFailure.LimitExceeded]; entries whose
     * names are no valid names of a path are left out and counted as refusals. Entries that
     * [com.davils.katalog.core.ignore.IgnoreRules] ignore are listed all the same; only a walk and a refresh leave
     * them out.
     *
     * @param path the directory.
     * @return the entries, ordered by their names as the mount compares them, or the failure.
     * @since 1.0.0
     */
    public suspend fun list(path: Path): FileResult<List<FileEntry>> = when (val listed = walks.list(path)) {
        is FileResult.Success -> FileResult.Success(listed.value.map { facts -> FileEntry(runtime.snapshot, facts) })
        is FileResult.Failure -> listed
    }

    /**
     * Returns a cold flow of the content of the file at [path] from [offset] on, at most [length] bytes, in chunks of
     * at most [FileSystemConfiguration.chunkSize] bytes.
     *
     * The flow holds a place of the bulkhead of the mount while it is collected and waits at most the timeout of the
     * mount for each chunk. It stops with [FileFailure.LimitExceeded] once more than [FileLimits.maxFileSize] bytes
     * were read; a failure is always the last element.
     *
     * @param path the file.
     * @param offset the first byte, not negative; 0 by default.
     * @param length the most bytes, not negative, or `null` for the rest of the file; `null` by default.
     * @return the chunks.
     * @throws IllegalArgumentException if [offset] or [length] is negative.
     * @since 1.0.0
     */
    public fun read(path: Path, offset: Long = 0L, length: Long? = null): Flow<FileResult<ByteString>> {
        require(offset >= 0L && (length == null || length >= 0L)) { "A range to read must not be negative" }
        return runtime.read(path, ByteRange(offset, length))
    }

    /**
     * Writes the content [chunks] gives to the file at [path], creating the directories above it.
     *
     * The write is atomic as far as the provider is; it fails with [FileFailure.LimitExceeded] once the file would
     * grow past [FileLimits.maxFileSize], whatever the provider does, and must complete within the timeout of the
     * mount. With [ifUnchanged], the write fails with [FileFailure.Conflict] unless the snapshot holds the file with
     * exactly that stamp; writes to one path through this file system are serialised for that check.
     *
     * @param path the file.
     * @param chunks the content, collected once.
     * @param mode how the old content is treated; [WriteMode.Replace] by default.
     * @param ifUnchanged the stamp the file must still have, or `null` for an unconditional write; `null` by
     * default.
     * @return the attributes of the written file, or the failure.
     * @since 1.0.0
     */
    public suspend fun write(
        path: Path,
        chunks: Flow<ByteString>,
        mode: WriteMode = WriteMode.Replace,
        ifUnchanged: ModificationStamp? = null,
    ): FileResult<FileAttributes> = runtime.mutations.write(
        path = path,
        chunks = chunks,
        mode = mode,
        ifUnchanged = ifUnchanged,
        name = OperationName.Write,
    )

    /**
     * Creates the directory at [path] and the directories above it.
     *
     * @param path the directory.
     * @return the attributes of the directory, or the failure.
     * @since 1.0.0
     */
    public suspend fun createDirectory(path: Path): FileResult<FileAttributes> = runtime.mutations.createDirectory(path)

    /**
     * Deletes the entry at [path]; with [isRecursive], a directory with everything below it, at most
     * [FileLimits.maxOperationEntries] entries.
     *
     * A recursive deletion does not stop at the first failure: it deletes what it can and fails with
     * [FileFailure.Incomplete], which lists every failure, if anything is left.
     *
     * @param path the entry.
     * @param isRecursive whether a directory is deleted with its content; `false` by default.
     * @return success, or the failure.
     * @since 1.0.0
     */
    public suspend fun delete(path: Path, isRecursive: Boolean = false): FileResult<Unit> =
        runtime.transfers.delete(path, isRecursive)

    /**
     * Copies the entry at [source], a directory with everything below it, to [target], which may lie in another
     * mount.
     *
     * A copy visits at most [FileLimits.maxOperationEntries] entries and copies at most
     * [FileLimits.maxOperationBytes] bytes. It does not stop at the first failure: it fails with
     * [FileFailure.Incomplete], which lists every failure, and removes what it copied if [target] was not there
     * before.
     *
     * @param source the entry to copy.
     * @param target where the copy goes; not inside [source].
     * @param isOverwriting whether entries at [target] are replaced; `false` by default.
     * @return the attributes of the copy, or the failure.
     * @since 1.0.0
     */
    public suspend fun copy(source: Path, target: Path, isOverwriting: Boolean = false): FileResult<FileAttributes> =
        runtime.transfers.copy(source, target, isOverwriting)

    /**
     * Moves the entry at [source] to [target]; the access rules check [FileOperation.Move] on [source] and
     * [FileOperation.Create] on [target].
     *
     * Within one mount the provider moves in one step. Across mounts, or in and out of archives, the entry is
     * copied, the copy is verified by its size and the source by its size and time of change, and only then is the
     * source deleted; if any step fails, the copy is removed again and the move fails with [FileFailure.Incomplete],
     * whose rollback tells whether that worked.
     *
     * @param source the entry to move.
     * @param target where it goes; not inside [source].
     * @param isOverwriting whether an entry at [target] is replaced; `false` by default.
     * @return the attributes of the moved entry, or the failure.
     * @since 1.0.0
     */
    public suspend fun move(source: Path, target: Path, isOverwriting: Boolean = false): FileResult<FileAttributes> =
        runtime.transfers.move(source, target, isOverwriting)

    /**
     * Takes a lock on the entry at [path], waiting at most [timeout] for a conflicting lock to go away.
     *
     * @param path the entry.
     * @param isShared whether the lock is shared; `false` by default.
     * @param timeout how long to wait, at most [FileSystemLimits.HARD_TIMEOUT]; 10 seconds by default.
     * @return the lock, [FileFailure.Locked] after the wait, or another failure.
     * @throws IllegalArgumentException if [timeout] is negative or longer than [FileSystemLimits.HARD_TIMEOUT].
     * @since 1.0.0
     */
    public suspend fun lock(
        path: Path,
        isShared: Boolean = false,
        timeout: Duration = DEFAULT_LOCK_TIMEOUT,
    ): FileResult<FileLock> {
        require(
            !timeout.isNegative() && timeout <= FileSystemLimits.HARD_TIMEOUT,
        ) { "The timeout of a lock is out of range" }
        return runtime.mutations.lock(path, isShared, timeout)
    }

    /**
     * Returns the permissions of the entry at [path].
     *
     * @param path the entry.
     * @return the permissions, or the failure.
     * @since 1.0.0
     */
    public suspend fun permissions(path: Path): FileResult<FilePermissions> = runtime.mutations.permissions(path)

    /**
     * Gives the entry at [path] the permissions [permissions]; checked as [FileOperation.Write].
     *
     * @param path the entry.
     * @param permissions the new permissions.
     * @return success, or the failure.
     * @since 1.0.0
     */
    public suspend fun setPermissions(path: Path, permissions: FilePermissions): FileResult<Unit> =
        runtime.mutations.setPermissions(path, permissions)

    /**
     * Returns the owner of the entry at [path].
     *
     * @param path the entry.
     * @return the owner, or the failure.
     * @since 1.0.0
     */
    public suspend fun owner(path: Path): FileResult<FileOwner> = runtime.mutations.owner(path)

    /**
     * Creates a symbolic link at [link] that points to [target]; checked as [FileOperation.Create].
     *
     * The file system never follows a link itself; what a link means is up to the provider, which keeps every
     * resolution below its root.
     *
     * @param link where the link goes.
     * @param target the target as it is stored, at most [FileSystemLimits.MAX_LINK_TARGET_LENGTH] characters.
     * @return the attributes of the link, [FileFailure.LimitExceeded] for a target that is too long, or another
     * failure.
     * @since 1.0.0
     */
    public suspend fun createSymbolicLink(link: Path, target: String): FileResult<FileAttributes> =
        runtime.mutations.createSymbolicLink(link, target)

    /**
     * Returns the target of the symbolic link at [path].
     *
     * @param path the link.
     * @return the target, or the failure.
     * @since 1.0.0
     */
    public suspend fun readLink(path: Path): FileResult<String> = runtime.mutations.readLink(path)

    /**
     * Returns a cold flow of the entries below [path], level by level, that [glob] matches relative to [path].
     *
     * A walk lists [FileSystemConfiguration.walkParallelism] directories at a time, records them in the snapshot,
     * leaves out what the ignore rules match and never descends into it. It visits at most
     * [FileLimits.maxOperationEntries] entries and then ends with [FileFailure.Incomplete]; a directory it cannot
     * list is a failure in the flow, and the walk goes on.
     *
     * @param path the directory to walk.
     * @param glob the entries to emit; every entry by default.
     * @param maxDepth how many levels below [path] to descend, at least 1; [FileLimits.maxDepth] of the file system
     * by default.
     * @return the entries and the failures.
     * @throws IllegalArgumentException if [maxDepth] is not positive.
     * @since 1.0.0
     */
    public fun walk(
        path: Path,
        glob: Glob = Glob.MATCH_ALL,
        maxDepth: Int = configuration.limits.maxDepth,
    ): Flow<FileResult<FileEntry>> {
        require(maxDepth > 0) { "A walk descends at least one level" }
        return walks.walk(path, glob, maxDepth)
    }

    /**
     * Watches [path]: returns a cold flow of the change batches that concern it, after a refresh of [path] when it is
     * collected; checked as [FileOperation.Watch].
     *
     * @param path the path to watch.
     * @param isRecursive whether everything below [path] is watched, or only [path] and its direct entries; `true`
     * by default.
     * @return the flow, or the failure.
     * @since 1.0.0
     */
    public suspend fun watch(path: Path, isRecursive: Boolean = true): FileResult<Flow<FileChangeBatch>> {
        when (val located = runtime.operations.located(path, FileOperation.Watch)) {
            is ProviderResult.Success -> located.value.lease?.release()
            is ProviderResult.Failure -> return FileResult.Failure(path, located.failure)
        }
        val batches = runtime.publisher.subscribe(
            { batch -> batch.under(path, isRecursive) },
        ) { refresh(path, isRecursive) }
        return FileResult.Success(batches)
    }

    /**
     * Lists [path] again, with everything below it if [isRecursive], and returns what changed; checked as
     * [FileOperation.List].
     *
     * Refreshes of one mount run one after another, and requests that wait together are merged.
     *
     * @param path the path to refresh.
     * @param isRecursive whether everything below [path] is listed again; `false` by default.
     * @return the changes, or the failure.
     * @since 1.0.0
     */
    public suspend fun refresh(path: Path, isRecursive: Boolean = false): FileResult<FileChangeBatch> =
        runtime.refresh(path, isRecursive)

    /**
     * Closes the file system: stops the refreshes and the watchers, detaches every mount, closes every provider and
     * archive and ends the flows of changes. Closing again does nothing; every later operation fails with
     * [FileFailure.Unavailable].
     *
     * @since 1.0.0
     */
    public suspend fun close() {
        runtime.close()
    }

    /**
     * Returns the health of the file system: down once it is closed, degraded if a watcher gave up or at least half of
     * the recent operations failed through a timeout, an overload or a fault of a provider, up otherwise.
     *
     * @return the health.
     * @since 1.0.0
     */
    override suspend fun check(): Health {
        if (isClosed) return Health.down(ReasonCode.StateMatched)
        val hasFailedWatcher = runtime.table.all.any { mount ->
            mount.watcher?.run { state.value } is WatcherState.Failed
        }
        val reason = ReasonCode.StateMatched.takeIf { hasFailedWatcher }
            ?: ReasonCode.ThresholdCrossed.takeIf { runtime.telemetry.health.isDegraded() }
        return reason?.let { found -> Health.degraded(found) } ?: Health.Up
    }

    /**
     * Returns the file system with its schemes and whether it is closed.
     *
     * @return the file system.
     * @since 1.0.0
     */
    override fun toString(): String = "FileSystem(mounts=${mounts.map { mount -> mount.scheme }}, isClosed=$isClosed)"

    internal suspend fun attachDeclared(): FileResult<Unit> {
        val failure = configuration.mounts.firstNotNullOfOrNull { declared ->
            runtime.attach(
                declared,
            ) as? FileResult.Failure
        }
        if (failure == null) runtime.created()
        return failure ?: FileResult.Success(Unit)
    }

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default timeout of [lock].
         *
         * @since 1.0.0
         */
        public val DEFAULT_LOCK_TIMEOUT: Duration = 10.seconds

        /**
         * The default interval of [com.davils.katalog.core.follow].
         *
         * @since 1.1.0
         */
        public val DEFAULT_FOLLOW_INTERVAL: Duration = 500.milliseconds
    }
}
