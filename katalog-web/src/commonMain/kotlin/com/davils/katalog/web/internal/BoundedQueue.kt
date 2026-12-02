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

package com.davils.katalog.web.internal

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.channels.Channel

internal class BoundedQueue<T : Any>(private val capacity: Int, private val overflow: T) {
    private val lock: Guard = guard()
    private val items: ArrayDeque<T> = ArrayDeque()
    private val signal: Channel<Unit> = Channel(capacity = Channel.CONFLATED)

    fun offer(item: T) {
        lock.locked {
            val isFull = items.size >= capacity
            if (isFull) items.clear()
            items.addLast(overflow.takeIf { isFull } ?: item)
        }
        signal.trySend(Unit)
    }

    suspend fun take(): List<T> {
        signal.receive()
        return lock.locked {
            val taken = items.toList()
            items.clear()
            taken
        }
    }
}
