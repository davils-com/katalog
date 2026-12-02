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

package com.davils.katalog.testing

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WatchableProvider
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * A watchable provider whose watch a test drives by hand: it reads and lists through [delegate], and every call of
 * [watch] either takes the next failure scripted with [failNextStart] or opens a watch whose hints the test sends
 * with [emit] and that it ends with [end] or [fail].
 *
 * It lets a test reproduce what a watcher of a disk does, such as an overflow, a crash of the native watch or a
 * watch that cannot start, without a disk. It is safe to use from several coroutines at once.
 *
 * @property delegate the provider that answers every call but [watch]; an empty provider in memory by default.
 * @since 1.0.0
 */
public class FakeWatchProvider(public val delegate: FileProvider = memoryProvider()) :
    WatchableProvider,
    FileProvider by delegate {
    private val lock: Guard = guard()
    private val failures: ArrayDeque<FileFailure> = ArrayDeque()
    private var current: Channel<ProviderHint>? = null
    private var count: Int = 0

    /**
     * How many times [watch] was called.
     *
     * @since 1.0.0
     */
    public val starts: Int get() = lock.locked { count }

    /**
     * Whether a watch is open: it started and was neither ended nor failed by the test.
     *
     * @since 1.0.0
     */
    public val isWatching: Boolean get() = lock.locked { current != null }

    /**
     * Lets the next call of [watch] fail with [failure].
     *
     * @param failure the failure the start answers.
     * @since 1.0.0
     */
    public fun failNextStart(failure: FileFailure) {
        lock.locked { failures.addLast(failure) }
    }

    /**
     * Sends [hint] on the open watch.
     *
     * @param hint the hint.
     * @return `true` if a watch was open to take it.
     * @since 1.0.0
     */
    public fun emit(hint: ProviderHint): Boolean {
        val channel = lock.locked { current } ?: return false
        return channel.trySend(hint).isSuccess
    }

    /**
     * Ends the open watch as a watch of a disk ends when the operating system closes it.
     *
     * @since 1.0.0
     */
    public fun end() {
        val channel = taken()
        channel?.close()
    }

    /**
     * Fails the open watch with [cause], as a crash of a native watch does.
     *
     * @param cause what the flow of the watch throws.
     * @since 1.0.0
     */
    public fun fail(cause: Throwable) {
        val channel = taken()
        channel?.close(cause)
    }

    override suspend fun watch(): ProviderResult<Flow<ProviderHint>> {
        val failure = lock.locked {
            count++
            failures.removeFirstOrNull()
        }
        if (failure != null) return ProviderResult.Failure(failure)
        val channel = Channel<ProviderHint>(Channel.UNLIMITED)
        lock.locked { current = channel }
        return ProviderResult.Success(channel.receiveAsFlow())
    }

    private fun taken(): Channel<ProviderHint>? = lock.locked {
        val channel = current
        current = null
        channel
    }

    /**
     * Returns the fake with its number of starts.
     *
     * @return the fake.
     * @since 1.0.0
     */
    override fun toString(): String = "FakeWatchProvider(starts=$starts)"
}
