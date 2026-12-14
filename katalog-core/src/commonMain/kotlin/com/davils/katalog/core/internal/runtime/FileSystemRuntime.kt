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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.FileSystemConfiguration
import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.internal.append.AppendSession
import com.davils.katalog.core.internal.layer.LayerCache
import com.davils.katalog.core.internal.layer.Lease
import com.davils.katalog.core.internal.log.FileSystemLog
import com.davils.katalog.core.internal.refresh.RefreshCoordinator
import com.davils.katalog.core.internal.refresh.RefreshRequest
import com.davils.katalog.core.internal.refresh.RefreshRun
import com.davils.katalog.core.internal.snapshot.SequenceCounter
import com.davils.katalog.core.internal.snapshot.Snapshot
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.internal.watch.HintWindow
import com.davils.katalog.core.internal.watch.MountWatcher
import com.davils.katalog.core.internal.watch.RestartSchedule
import com.davils.katalog.core.internal.watch.WatchContext
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.log.FailureLogging
import com.davils.katalog.core.mount.MountConfiguration
import com.davils.katalog.core.mount.MountSource
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WatchableProvider
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.core.provider.map
import com.davils.kontinuity.core.Environment
import com.davils.kontinuity.core.environment
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import com.davils.kontinuity.core.log.FailureLogging as ResilienceFailures

private const val TOO_MANY_MOUNTS: String = "the scheme is taken or the file system holds the most mounts it may"

internal class FileSystemRuntime(val configuration: FileSystemConfiguration) {
    private val job: Job = SupervisorJob(configuration.scope.coroutineContext[Job])
    private val scope: CoroutineScope = CoroutineScope(configuration.scope.coroutineContext + job)
    private val closed: AtomicBoolean = AtomicBoolean(false)
    private val sequence: SequenceCounter = SequenceCounter()
    private val schedule: RestartSchedule = RestartSchedule(configuration.watcherBackoff, configuration.entropy)
    private val log: FileSystemLog = FileSystemLog(configuration.logging)
    private val environment: Environment = environment {
        timeSource = configuration.timeSource
        logging {
            logger = log.resilience
            failures = resilienceFailures(configuration.logging.failures)
        }
    }

    val snapshot: Snapshot = Snapshot(configuration.maxSnapshotNodes, sequence)
    val table: MountTable = MountTable()
    val telemetry: FileSystemTelemetry = FileSystemTelemetry(
        bus = configuration.events,
        registry = configuration.meters,
        tracer = configuration.tracer,
        log = log,
    )
    val publisher: EventPublisher = EventPublisher(
        roots = { table.all.map { mount -> Path.root(mount.scheme) } },
        sequence = sequence,
        capacity = configuration.changeBuffer,
    )
    private val layers: LayerCache = LayerCache(configuration.maxOpenArchives, log.mounts)
    val streams: Streams = Streams(configuration.chunkSize)
    private val resolver: Resolver = Resolver(
        table = table,
        layers = layers,
        openers = configuration.openers,
        streams = streams,
        telemetry = telemetry,
    )
    val operations: Operations = Operations(
        gate = Gate(table, telemetry) { closed.load() },
        resolver = resolver,
        telemetry = telemetry,
        timeSource = configuration.timeSource,
    )
    val changes: Changes = Changes(snapshot, publisher, telemetry) { operations }
    val mutations: Mutations = Mutations(
        operations = operations,
        changes = changes,
        snapshot = snapshot,
        telemetry = telemetry,
    )
    val transfers: Transfers = Transfers(
        operations = operations,
        mutations = mutations,
        changes = changes,
        streams = streams,
        telemetry = telemetry,
    ) { path -> limitsOf(path) }
    val appends: Appends = Appends(
        operations = operations,
        changes = changes,
        telemetry = telemetry,
        scope = scope,
    )
    val lineReads: LineReads = LineReads(this)
    val coordinator: RefreshCoordinator = RefreshCoordinator(
        scope,
        RefreshRun(
            snapshot = snapshot,
            mutations = mutations,
            changes = changes,
            ignoring = { path -> ignoring(path) },
            parallelism = configuration.refreshParallelism,
        ),
    )

    val isClosed: Boolean get() = closed.load()

    val loggingFailures: Long get() = log.writer.failureCount + environment.loggingFailures

    fun created() {
        log.mounts.created(table.all.size)
    }

    fun limitsOf(path: Path): FileLimits = table[path.scheme]?.limits ?: configuration.limits

    fun ignoring(path: Path): (List<String>) -> Boolean {
        val mount = table[path.scheme] ?: return { false }
        return { segments -> mount.ignore.matches(RelativePath.trusted(segments), mount.sensitivity) }
    }

    suspend fun attach(declared: MountConfiguration): FileResult<AttachedMount> {
        val root = Path.root(declared.scheme)
        val refusal = FileFailure.Unavailable(CLOSED).takeIf { isClosed }
            ?: FileFailure.Unavailable(TOO_MANY_MOUNTS).takeUnless { table.reserve(declared.scheme) }
        val attached = refusal?.let { refused -> FileResult.Failure(root, refused) } ?: sourced(declared, root)
        if (attached is FileResult.Failure) log.mounts.refused(declared.scheme, attached.failure)
        return attached
    }

    private suspend fun sourced(declared: MountConfiguration, root: Path): FileResult<AttachedMount> {
        val attached = when (val source = sourceOf(declared)) {
            is ProviderResult.Success -> FileResult.Success(attached(declared, source.value.first, source.value.second))
            is ProviderResult.Failure -> FileResult.Failure(root, source.failure)
        }
        if (attached is FileResult.Failure) table.release(declared.scheme)
        return attached
    }

    suspend fun detach(scheme: Scheme): Boolean {
        val appenders = table[scheme]?.let { attached -> appends.closeOn(attached) }.orEmpty()
        val mount = table.detach(scheme)
        val failure = mount?.let { found -> released(found) }
        appends.logged(appenders)
        mount?.let { found -> detached(found, failure) }
        return mount != null
    }

    suspend fun refresh(path: Path, isRecursive: Boolean): FileResult<FileChangeBatch> =
        when (val located = operations.located(path, FileOperation.List)) {
            is ProviderResult.Success -> scheduled(path, located.value, isRecursive)
            is ProviderResult.Failure -> FileResult.Failure(path, located.failure)
        }

    private suspend fun scheduled(path: Path, target: Target, isRecursive: Boolean): FileResult<FileChangeBatch> {
        target.lease?.release()
        val limits = target.mount.limits
        val maxDepth = limits.maxDepth.takeIf { isRecursive } ?: 0
        val request = RefreshRequest(
            path = path,
            isRecursive = isRecursive,
            maxDepth = maxDepth,
            origin = ChangeOrigin.External,
        )
        val completion = coordinator.refresh(request)
        completion.join()
        val closed = FileResult.Failure(path, FileFailure.Unavailable(CLOSED))
        return closed.takeIf { completion.isCancelled } ?: FileResult.Success(completion.await())
    }

    fun read(path: Path, range: ByteRange): Flow<FileResult<ByteString>> = flow {
        when (val located = operations.located(path, FileOperation.Read)) {
            is ProviderResult.Success -> {
                val target = located.value
                val budget = ByteBudget(target.mount.limits.maxFileSize)
                val chunks = streams.read(target = target, range = range, budget = budget, isAdmitted = true) { size ->
                    telemetry.read(path.scheme, size.toLong())
                }
                chunks.collect { chunk -> emit(chunk.at(path)) }
            }

            is ProviderResult.Failure -> {
                emit(FileResult.Failure(path, located.failure))
            }
        }
    }

    fun watchersChanged() {
        telemetry.watchers(table.all.mapNotNull { mount -> mount.watcher?.run { state.value } })
    }

    suspend fun close() {
        if (!closed.compareAndSet(expectedValue = false, newValue = true)) return
        val closing = withContext(NonCancellable) {
            val appenders = appends.closeAll()
            coordinator.close()
            val providers = table.detachAll().map { mount -> mount to released(mount) }
            val archive = layers.close()
            publisher.close()
            job.cancelAndJoin()
            Closing(appenders, providers, archive)
        }
        appends.logged(closing.appenders)
        closing.providers.forEach { [mount, failure] -> detached(mount, failure) }
        closing.archive?.let { cause -> log.mounts.archiveCloseFailed(cause) }
        log.mounts.closed()
    }

    private fun detached(mount: AttachedMount, failure: Throwable?) {
        if (mount.watcher != null) log.watchers.stopped(mount.scheme)
        failure?.let { cause -> log.mounts.providerCloseFailed(mount.scheme, cause) }
        log.mounts.detached(mount.scheme)
    }

    private fun ProviderResult<ByteString>.at(path: Path): FileResult<ByteString> = when (this) {
        is ProviderResult.Success -> FileResult.Success(value)
        is ProviderResult.Failure -> FileResult.Failure(path, failure)
    }

    private suspend fun sourceOf(declared: MountConfiguration): ProviderResult<Pair<FileProvider, Lease?>> =
        when (val source = declared.source) {
            is MountSource.Provider -> ProviderResult.Success(source.provider to null)
            is MountSource.Archive -> archiveOf(source.path)
            null -> ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Read))
        }

    private suspend fun archiveOf(path: Path): ProviderResult<Pair<FileProvider, Lease?>> {
        val lease = operations.located(path, FileOperation.Read).flatMap { host -> resolver.open(path, host) }
        return lease.map { opened -> opened.provider to opened }
    }

    private fun attached(declared: MountConfiguration, provider: FileProvider, lease: Lease?): AttachedMount {
        val limits = declared.limits ?: configuration.limits
        val mount = AttachedMount(
            configuration = declared,
            provider = provider,
            limits = limits,
            ignore = configuration.ignore + declared.ignore,
            resilience = Resilience(declared.timeout, declared.concurrency, environment),
            archive = lease,
            notes = log.writer.notesOrNull(),
        )
        snapshot.locked { attach(declared.scheme, declared.caseSensitivity) }
        table.attach(mount)
        mount.watcher = watcherOf(mount, limits)
        mount.watcher?.start()
        telemetry.mounted(declared, isArchive = lease != null, isWatched = mount.watcher != null)
        watchersChanged()
        return mount
    }

    private fun watcherOf(mount: AttachedMount, limits: FileLimits): MountWatcher? {
        val watchable = mount.provider.takeIf { mount.configuration.isWatched } as? WatchableProvider ?: return null
        val window = HintWindow(
            debounce = configuration.hintDebounce,
            maxLatency = configuration.hintMaxLatency,
            capacity = configuration.hintCapacity,
            maxDepth = limits.maxDepth,
        )
        val context = WatchContext(
            schedule = schedule,
            window = window,
            timeSource = configuration.timeSource,
            telemetry = telemetry,
            notes = mount.notes,
            submit = { request -> coordinator.submit(request) },
            onState = { watchersChanged() },
        )
        return MountWatcher(
            scope = scope,
            root = Path.root(mount.scheme),
            provider = watchable,
            resilience = mount.resilience,
            context = context,
        )
    }

    private suspend fun released(mount: AttachedMount): Throwable? = withContext(NonCancellable) {
        mount.watcher?.stop()
        coordinator.forget(mount.scheme)
        val events = mutableListOf<FileEvent>()
        snapshot.locked { detach(mount.scheme, events) }
        changes.publish(events, ChangeOrigin.Own)
        val closing = closedProvider(mount)
        mount.archive?.release()
        telemetry.unmounted(mount.scheme)
        watchersChanged()
        closing
    }

    private suspend fun closedProvider(mount: AttachedMount): Throwable? {
        if (mount.archive != null) return null
        return attempted { mount.provider.close() }.exceptionOrNull()
    }

    private fun resilienceFailures(failures: FailureLogging): ResilienceFailures = when (failures) {
        FailureLogging.Type -> ResilienceFailures.Type
        FailureLogging.Full -> ResilienceFailures.Full
    }

    private class Closing(
        val appenders: List<Pair<AppendSession, FileFailure>>,
        val providers: List<Pair<AttachedMount, Throwable?>>,
        val archive: Throwable?,
    )
}
