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

import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.path.Scheme
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred

internal class RefreshCoordinator(private val scope: CoroutineScope, private val run: RefreshRun) {
    private val lock: Guard = guard()
    private val queues: MutableMap<Scheme, MountQueue> = mutableMapOf()
    private var isClosed: Boolean = false

    fun refresh(request: RefreshRequest): Deferred<FileChangeBatch> {
        submit(request)
        return request.completion
    }

    fun submit(request: RefreshRequest) {
        val queue = lock.locked {
            queues.takeUnless { isClosed }?.getOrPut(request.path.scheme) { MountQueue(scope, run) }
        }
        if (queue == null) request.cancel()
        queue?.submit(request)
    }

    fun forget(scheme: Scheme) {
        lock.locked { queues.remove(scheme) }?.close()
    }

    fun close() {
        val all = lock.locked {
            isClosed = true
            val current = queues.values.toList()
            queues.clear()
            current
        }
        all.forEach { queue -> queue.close() }
    }
}
