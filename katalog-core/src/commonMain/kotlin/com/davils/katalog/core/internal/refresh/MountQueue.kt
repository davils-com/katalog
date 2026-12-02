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

package com.davils.katalog.core.internal.refresh

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal class MountQueue(scope: CoroutineScope, private val run: RefreshRun) {
    private val lock: Guard = guard()
    private val queue: RefreshQueue = RefreshQueue()
    private val signal: Channel<Unit> = Channel(Channel.CONFLATED)
    private val worker: Job = scope.launch { work() }

    fun submit(request: RefreshRequest) {
        lock.locked { queue.merge(request) }
        signal.trySend(Unit)
    }

    fun close() {
        signal.close()
        worker.cancel()
        lock.locked { queue.takeAll() }.forEach { request -> request.cancel() }
    }

    private suspend fun work() {
        while (signal.receiveCatching().isSuccess) {
            val taken = lock.locked { queue.takeAll() }
            process(taken)
        }
    }

    private suspend fun process(taken: List<RefreshRequest>) {
        try {
            val batch = run.execute(taken)
            taken.forEach { request -> request.complete(batch) }
        } finally {
            taken.forEach { request -> request.cancel() }
        }
    }
}
