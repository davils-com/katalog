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

package com.davils.katalog.core.internal.telemetry

import com.davils.katalog.core.FileSystemEvent
import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.internal.log.FileSystemLog
import com.davils.katalog.core.internal.log.LogNotes
import com.davils.katalog.core.mount.MountConfiguration
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Scheme
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.trace.Span
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.konfetti.core.Topic
import com.davils.konfetti.core.publish.PublishResult
import com.davils.kore.core.failure.isolated
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.Duration

private const val OPERATION_SPAN: String = "katalog.operation"
private const val SCHEME_ATTRIBUTE: String = "katalog.scheme"
private const val OPERATION_ATTRIBUTE: String = "katalog.operation"
private const val OUTCOME_ATTRIBUTE: String = "katalog.outcome"
private const val READ: String = "read"
private const val WRITE: String = "write"
private const val APPEND: String = "append"
private const val DENIED: String = "denied"
private const val LIMIT: String = "limit"
private const val CONFINEMENT: String = "confinement"
private const val INVALID_NAME: String = "invalid_name"
private const val UNSAFE_ENTRY: String = "unsafe_entry"

internal class FileSystemTelemetry(
    bus: EventBus?,
    registry: MeterRegistry?,
    private val tracer: Tracer,
    val log: FileSystemLog,
) {
    private val topic: Topic<FileSystemEvent>? = bus?.let { found -> topicOf(found) }
    private val meters: FileSystemMeters? = registry?.let { found -> FileSystemMeters(found) }
    private val rejectedEvents: AtomicLong = AtomicLong(0L)

    val health: HealthTracker = HealthTracker()

    fun start(scheme: Scheme, operation: OperationName): Span {
        val span = tracer.start(OPERATION_SPAN)
        span.attribute(key = SCHEME_ATTRIBUTE, value = scheme.value)
        span.attribute(key = OPERATION_ATTRIBUTE, value = operation.label)
        return span
    }

    fun concluded(
        scheme: Scheme,
        operation: Operated,
        failure: FileFailure?,
        elapsed: Duration,
        span: Span,
        notes: LogNotes?,
    ) {
        val outcome = Outcome.of(failure)
        val edge = health.record(Outcome.isFault(failure))
        meters?.operation(scheme = scheme.value, operation = operation.name.label, outcome = outcome, elapsed = elapsed)
        span.attribute(key = OUTCOME_ATTRIBUTE, value = outcome)
        span.end(SpanOutcome.Ok.takeIf { failure == null } ?: SpanOutcome.Error)
        (failure as? FileFailure.LimitExceeded)?.let { exceeded -> exceeded(scheme, exceeded) }
        if (failure == FileFailure.ConfinementBreach) breached(scheme, operation.operation, notes)
        if (edge == HealthEdge.Degraded) log.health.degraded()
        if (edge == HealthEdge.Recovered) log.health.recovered()
    }

    fun read(scheme: Scheme, amount: Long) {
        meters?.transferred(scheme = scheme.value, direction = READ, amount = amount)
    }

    fun written(scheme: Scheme, amount: Long) {
        meters?.transferred(scheme = scheme.value, direction = WRITE, amount = amount)
    }

    fun appended(scheme: Scheme, amount: Long) {
        meters?.transferred(scheme = scheme.value, direction = APPEND, amount = amount)
    }

    fun rotated(scheme: Scheme, keep: Int) {
        emit(FileSystemEvent.Rotated(scheme))
        log.appends.rotated(scheme, keep)
    }

    fun refusedNames(scheme: Scheme, count: Int) {
        if (count == 0) return
        repeat(count) { meters?.refused(scheme = scheme.value, reason = INVALID_NAME) }
        log.access.namesRefused(scheme, count)
    }

    fun entriesSkipped(scheme: Scheme, count: Int) {
        if (count <= 0) return
        repeat(count) { meters?.refused(scheme = scheme.value, reason = UNSAFE_ENTRY) }
        emit(FileSystemEvent.EntriesSkipped(scheme, count))
        log.access.entriesSkipped(scheme, count)
    }

    fun denied(scheme: Scheme, operation: FileOperation, refusal: AccessRefusal, principal: String?) {
        meters?.refused(scheme = scheme.value, reason = DENIED)
        emit(
            FileSystemEvent.AccessDenied(
                scheme = scheme,
                operation = operation,
                refusal = refusal,
                principal = principal,
            ),
        )
        log.access.denied(scheme = scheme, operation = operation, refusal = refusal, principal = principal)
    }

    fun mounted(declared: MountConfiguration, isArchive: Boolean, isWatched: Boolean) {
        val scheme = declared.scheme
        emit(FileSystemEvent.MountAttached(scheme, isArchive))
        log.mounts.attached(
            scheme = scheme,
            isArchive = isArchive,
            isWatched = isWatched,
            isReadOnly = declared.isReadOnly,
        )
    }

    fun unmounted(scheme: Scheme) {
        emit(FileSystemEvent.MountDetached(scheme))
    }

    fun watcherFailed(scheme: Scheme, attempt: Int, cause: String, delay: Duration) {
        emit(FileSystemEvent.WatcherFailed(scheme, attempt, cause))
        log.watchers.failed(scheme = scheme, attempt = attempt, cause = cause, delay = delay)
    }

    fun watcherRecovered(scheme: Scheme) {
        emit(FileSystemEvent.WatcherRecovered(scheme))
        log.watchers.recovered(scheme)
    }

    fun watcherGivenUp(scheme: Scheme, cause: String) {
        emit(FileSystemEvent.WatcherGivenUp(scheme, cause))
        log.watchers.gaveUp(scheme, cause)
    }

    fun watchers(states: List<WatcherState>) {
        val counts = states.groupingBy { state -> Outcome.label(state.toString().substringBefore('(')) }.eachCount()
        meters?.watchers(WATCHER_STATES.associateWith { state -> counts[state] ?: 0 })
    }

    fun nodes(count: Int) {
        meters?.nodes(count)
    }

    private fun exceeded(scheme: Scheme, failure: FileFailure.LimitExceeded) {
        meters?.refused(scheme = scheme.value, reason = LIMIT)
        emit(
            FileSystemEvent.LimitExceeded(
                scheme = scheme,
                limit = failure.limit,
                actual = failure.actual,
                allowed = failure.allowed,
            ),
        )
        log.access.exceeded(scheme = scheme, limit = failure.limit, actual = failure.actual, allowed = failure.allowed)
    }

    private fun breached(scheme: Scheme, operation: FileOperation, notes: LogNotes?) {
        meters?.refused(scheme = scheme.value, reason = CONFINEMENT)
        emit(FileSystemEvent.ConfinementBreached(scheme, operation))
        log.access.breached(scheme, operation, notes)
    }

    private fun emit(event: FileSystemEvent) {
        val target = topic?.takeIf { listened -> listened.hasConsumers } ?: return
        val offered = isolated { target.offer(event) }
        if (offered.getOrNull() is PublishResult.Published) return
        val rejected = rejectedEvents.incrementAndFetch()
        meters?.rejected(rejected)
        val failure = offered.exceptionOrNull()
        if (failure != null) log.health.eventFailed(failure)
        if (failure == null) log.health.eventsRejected(rejected)
    }

    private companion object {
        val WATCHER_STATES: List<String> = listOf("starting", "watching", "restarting", "failed", "stopped")

        fun topicOf(bus: EventBus): Topic<FileSystemEvent> {
            if (FileSystemEvent.TOPIC !in bus) bus.declare(FileSystemEvent.TOPIC)
            return bus[FileSystemEvent.TOPIC]
        }
    }
}
