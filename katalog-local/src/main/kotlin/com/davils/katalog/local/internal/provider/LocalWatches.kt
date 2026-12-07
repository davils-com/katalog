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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.WatcherPreference
import com.davils.katalog.local.internal.WatchRoot
import com.davils.katalog.local.internal.WatcherKind
import com.davils.katalog.local.internal.WatcherSelection
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.katalog.local.internal.watch.Watcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val OWN_HINTS: Int = 256

internal class LocalWatches(
    private val platform: LocalPlatform,
    private val preference: WatcherPreference,
    private val context: CoroutineContext,
    private val log: LocalLog,
) {
    private val own = MutableSharedFlow<ProviderHint>(
        extraBufferCapacity = OWN_HINTS,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    fun hint(hint: ProviderHint) {
        own.tryEmit(hint)
    }

    fun start(host: LocalHost, root: HostPath): ProviderResult<Flow<ProviderHint>> {
        val kind = WatcherSelection.kindOf(preference, platform.system, platform.isNativeLoaded)
        val isFallback = WatcherSelection.isFallback(preference, platform.system, platform.isNativeLoaded)
        if (isFallback) log.watcherFallback(platform.system)
        val watchRoot = WatchRoot(path = root, realPath = platform.realPath(root)) { names ->
            host.stat(names, followsLinks = false) is HostResult.Ok
        }
        return when (val opened = platform.watchers.open(kind, watchRoot)) {
            is HostResult.Ok -> ProviderResult.Success(flowOf(kind, opened.value))
            is HostResult.Failed -> refused(kind, opened.failure)
        }
    }

    private fun refused(kind: WatcherKind, failure: HostFailure): ProviderResult<Flow<ProviderHint>> {
        log.watcherRefused(kind, failure)
        return ProviderFailures.failed(FileFailure.Unavailable(ProviderFailures.NO_WATCH))
    }

    private fun flowOf(kind: WatcherKind, watcher: Watcher?): Flow<ProviderHint> = flow {
        coroutineScope {
            val hints = Channel<ProviderHint>(capacity = OWN_HINTS, onBufferOverflow = BufferOverflow.DROP_OLDEST)
            launch(start = CoroutineStart.UNDISPATCHED) { own.collect { hint -> hints.send(hint) } }
            if (watcher != null) launch { polled(kind, watcher, hints) }
            try {
                if (watcher != null) log.watcherOpened(kind)
                for (hint in hints) emit(hint)
            } finally {
                watcher?.close()
                coroutineContext.cancelChildren()
            }
        }
    }

    private tailrec suspend fun polled(kind: WatcherKind, watcher: Watcher, hints: SendChannel<ProviderHint>) {
        val polled = runInterruptible(context) { watcher.poll(Duration.ZERO) }
        val found = when (polled) {
            is HostResult.Failed -> return stopped(kind, polled.failure)
            is HostResult.Ok -> polled.value
        }
        found.forEach { hint -> hints.send(ProviderConversions.hintOf(hint)) }
        if (found.isEmpty()) delay(POLL)
        polled(kind, watcher, hints)
    }

    private fun stopped(kind: WatcherKind, failure: HostFailure) {
        if (failure != HostFailure.Closed) log.watcherStopped(kind, failure)
    }

    private companion object {
        val POLL = 100.milliseconds
    }
}
