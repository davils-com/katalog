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

import com.davils.katalog.core.internal.refresh.RefreshRequest
import com.davils.katalog.core.provider.ProviderHint
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class HintCollector(
    private val hints: ReceiveChannel<ProviderHint>,
    private val overflow: AtomicBoolean,
    private val pending: PendingHints,
    private val window: HintWindow,
    private val timeSource: TimeSource.WithComparableMarks,
    private val submit: (RefreshRequest) -> Unit,
) {
    suspend fun run() {
        var first = hints.receiveCatching().getOrNull()
        while (first != null) {
            pending.fold(first)
            collectWindow()
            if (overflow.exchange(false)) pending.overflowed()
            pending.drain().forEach { request -> submit(request) }
            first = hints.receiveCatching().getOrNull()
        }
    }

    private suspend fun collectWindow() {
        val started = timeSource.markNow()
        var isOpen = true
        while (isOpen) {
            val remaining = minOf(a = window.debounce, b = window.maxLatency - started.elapsedNow())
            val next = withTimeoutOrNull(remaining.coerceAtLeast(Duration.ZERO)) { hints.receiveCatching().getOrNull() }
            next?.let { hint -> pending.fold(hint) }
            isOpen = next != null
        }
    }
}
