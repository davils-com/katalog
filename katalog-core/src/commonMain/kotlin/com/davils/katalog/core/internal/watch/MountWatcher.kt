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

package com.davils.katalog.core.internal.watch

import com.davils.katalog.core.internal.log.TrackLoss
import com.davils.katalog.core.internal.runtime.Resilience
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.internal.telemetry.Outcome
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WatchableProvider
import com.davils.katalog.core.provider.getOrNull
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val ENDED: String = "ended"

internal class MountWatcher(
    scope: CoroutineScope,
    private val root: Path,
    private val provider: WatchableProvider,
    private val resilience: Resilience,
    private val context: WatchContext,
) {
    private val schedule: RestartSchedule = context.schedule
    private val window: HintWindow = context.window
    private val telemetry: FileSystemTelemetry = context.telemetry

    private val mutableState: MutableStateFlow<WatcherState> = MutableStateFlow(WatcherState.Starting)
    private val overflow: AtomicBoolean = AtomicBoolean(false)
    private val job: Job = scope.launch(start = CoroutineStart.LAZY) { supervise() }

    val state: StateFlow<WatcherState> = mutableState.asStateFlow()

    fun start() {
        job.start()
    }

    suspend fun stop() {
        job.cancelAndJoin()
        moved(WatcherState.Stopped)
    }

    private suspend fun supervise() = coroutineScope {
        val hints = Channel<ProviderHint>(window.capacity)
        val pending = PendingHints(
            root = root,
            maxDepth = window.maxDepth,
            maxPending = window.capacity,
            onDropped = { telemetry.log.watchers.dropped(root.scheme) },
        ) { lost(TrackLoss.Backlog) }
        val collector = HintCollector(
            hints = hints,
            overflow = overflow,
            pending = pending,
            window = window,
            timeSource = context.timeSource,
            submit = context.submit,
        )
        val collecting = launch { collector.run() }
        pump(hints)
        hints.close()
        collecting.join()
    }

    private suspend fun pump(hints: Channel<ProviderHint>) {
        var failures = 0
        var isRunning = true
        while (isRunning) {
            val started = context.timeSource.markNow()
            val cause = attempt(hints, isRecovering = failures > 0)
            failures = schedule.failuresAfter(failures, started.elapsedNow())
            isRunning = failures < schedule.maxConsecutiveFailures
            if (isRunning) restarting(hints, failures, cause)
            if (!isRunning) givenUp(cause)
        }
    }

    private suspend fun attempt(hints: Channel<ProviderHint>, isRecovering: Boolean): String {
        moved(WatcherState.Starting)
        val started = resilience.call { provider.watch() }
        val flow = started.getOrNull()
            ?: return Outcome.of((started as ProviderResult.Failure).failure)
        moved(WatcherState.Watching)
        telemetry.log.watchers.watching(root.scheme)
        if (isRecovering) telemetry.watcherRecovered(root.scheme)
        offer(hints, ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true))
        return pumped(flow, hints)
    }

    private suspend fun pumped(flow: Flow<ProviderHint>, hints: Channel<ProviderHint>): String {
        val collected = attempted { flow.collect { hint -> pumpedHint(hints, hint) } }
        return collected.exceptionOrNull()?.let { cause -> Outcome.label(cause::class.simpleName.orEmpty()) } ?: ENDED
    }

    private suspend fun restarting(hints: Channel<ProviderHint>, failures: Int, cause: String) {
        val pause = schedule.delayBefore(failures)
        moved(WatcherState.Restarting(failures, cause))
        telemetry.watcherFailed(scheme = root.scheme, attempt = failures, cause = cause, delay = pause)
        offer(hints, ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true))
        delay(pause)
    }

    private fun givenUp(cause: String) {
        moved(WatcherState.Failed(cause))
        telemetry.watcherGivenUp(root.scheme, cause)
    }

    private fun pumpedHint(hints: Channel<ProviderHint>, hint: ProviderHint) {
        if (hint is ProviderHint.Resync) lost(TrackLoss.Provider)
        offer(hints, hint)
    }

    private fun lost(cause: TrackLoss) {
        telemetry.log.watchers.lostTrack(scheme = root.scheme, cause = cause, notes = context.notes)
    }

    private fun offer(hints: Channel<ProviderHint>, hint: ProviderHint) {
        if (!hints.trySend(hint).isSuccess) overflow.store(true)
    }

    private fun moved(next: WatcherState) {
        mutableState.value = next
        context.onState()
    }
}
