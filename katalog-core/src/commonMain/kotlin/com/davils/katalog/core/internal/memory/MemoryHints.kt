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

package com.davils.katalog.core.internal.memory

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.takeWhile
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class MemoryHints(capacity: Int) {
    private val shared: MutableSharedFlow<Hint> = MutableSharedFlow(extraBufferCapacity = capacity)
    private val overflown: AtomicBoolean = AtomicBoolean(false)

    val flow: Flow<ProviderHint> get() = shared.takeWhile { hint -> !hint.isEnd }.mapNotNull { hint -> hint.hint }

    fun touched(path: RelativePath) {
        offer(ProviderHint.Touched(path.parentOrRoot))
        offer(ProviderHint.Touched(path))
    }

    fun moved(from: RelativePath, to: RelativePath) {
        offer(ProviderHint.Moved(from, to))
    }

    fun resync(path: RelativePath, isRecursive: Boolean) {
        offer(ProviderHint.Resync(path, isRecursive))
    }

    fun end() {
        shared.tryEmit(Hint(null))
    }

    private fun offer(hint: ProviderHint) {
        val resync = Hint(ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true))
        val isRecovered = overflown.load() && shared.tryEmit(resync)
        if (isRecovered) overflown.store(false)
        if (!shared.tryEmit(Hint(hint))) overflown.store(true)
    }

    private class Hint(val hint: ProviderHint?) {
        val isEnd: Boolean get() = hint == null
    }
}
