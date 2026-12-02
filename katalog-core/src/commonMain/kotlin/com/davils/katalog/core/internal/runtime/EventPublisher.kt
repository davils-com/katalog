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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.internal.snapshot.SequenceCounter
import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class EventPublisher(
    private val roots: () -> List<Path>,
    private val sequence: SequenceCounter,
    private val capacity: Int,
) {
    private val lock: Guard = guard()
    private val subscribers: MutableList<Subscriber> = mutableListOf()
    private val versions: AtomicLong = AtomicLong(0L)
    private var isClosed: Boolean = false

    val version: Long get() = versions.load()

    fun offer(batch: FileChangeBatch) {
        if (batch.isEmpty) return
        val current = lock.locked {
            versions.store(maxOf(a = versions.load(), b = batch.version))
            subscribers.toList()
        }
        current.forEach { subscriber -> subscriber.offer(batch) }
    }

    fun subscribe(
        filter: (FileChangeBatch) -> FileChangeBatch?,
        onSubscribed: suspend () -> Unit,
    ): Flow<FileChangeBatch> = flow {
        val subscriber = Subscriber(capacity, filter)
        val isOpen = lock.locked {
            if (!isClosed) subscribers += subscriber
            !isClosed
        }
        if (isOpen) stream(subscriber, onSubscribed)
    }

    fun close() {
        val all = lock.locked {
            isClosed = true
            val current = subscribers.toList()
            subscribers.clear()
            current
        }
        all.forEach { subscriber -> subscriber.close() }
    }

    private suspend fun FlowCollector<FileChangeBatch>.stream(
        subscriber: Subscriber,
        onSubscribed: suspend () -> Unit,
    ) {
        try {
            onSubscribed()
            for (batch in subscriber.batches) {
                if (subscriber.caughtUp()) emit(resynchronisation())
                subscriber.filter(batch)?.let { filtered -> emit(filtered) }
            }
        } finally {
            lock.locked { subscribers -= subscriber }
        }
    }

    private fun resynchronisation(): FileChangeBatch {
        val events = roots().map { root -> FileEvent.Resynchronized(sequence.next(), root, isRecursive = true) }
        return FileChangeBatch(version, events, ChangeOrigin.Resynchronization)
    }
}
