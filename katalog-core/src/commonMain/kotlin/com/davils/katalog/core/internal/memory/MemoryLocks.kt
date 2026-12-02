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

package com.davils.katalog.core.internal.memory

import com.davils.katalog.core.path.RelativePath
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

internal class MemoryLocks {
    private val lock: Guard = guard()
    private val shared: MutableMap<RelativePath, Int> = mutableMapOf()
    private val exclusive: MutableSet<RelativePath> = mutableSetOf()
    private val releases: MutableStateFlow<Long> = MutableStateFlow(0L)

    suspend fun acquire(path: RelativePath, isShared: Boolean, timeout: Duration): Boolean {
        if (tryAcquire(path, isShared)) return true
        return withTimeoutOrNull(timeout) { releases.first { tryAcquire(path, isShared) } } != null
    }

    fun release(path: RelativePath, isShared: Boolean) {
        lock.locked {
            val holders = (shared[path] ?: 0) - 1
            if (isShared && holders > 0) shared[path] = holders
            if (isShared && holders <= 0) shared.remove(path)
            if (!isShared) exclusive.remove(path)
        }
        releases.update { count -> count + 1 }
    }

    private fun tryAcquire(path: RelativePath, isShared: Boolean): Boolean = lock.locked {
        val holders = shared[path] ?: 0
        val isFree = path !in exclusive && (isShared || holders == 0)
        if (isFree && isShared) shared[path] = holders + 1
        if (isFree && !isShared) exclusive += path
        isFree
    }
}
