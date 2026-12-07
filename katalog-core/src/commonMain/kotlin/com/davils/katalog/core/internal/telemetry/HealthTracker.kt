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

package com.davils.katalog.core.internal.telemetry

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard

private const val WINDOW: Int = 64
private const val MINIMUM_SAMPLES: Int = 16
private const val DEGRADED_SHARE: Int = 2
private const val RECOVERED_SHARE: Int = 4

internal class HealthTracker {
    private val lock: Guard = guard()
    private val faults: BooleanArray = BooleanArray(WINDOW)
    private var recorded: Int = 0
    private var faulty: Int = 0
    private var next: Int = 0
    private var isLoggedDegraded: Boolean = false

    fun record(isFault: Boolean): HealthEdge = lock.locked {
        if (recorded == WINDOW && faults[next]) faulty--
        if (isFault) faulty++
        faults[next] = isFault
        next = (next + 1) % WINDOW
        recorded = minOf(a = recorded + 1, b = WINDOW)
        edge()
    }

    fun isDegraded(): Boolean = lock.locked { degraded() }

    private fun degraded(): Boolean = recorded >= MINIMUM_SAMPLES && faulty * DEGRADED_SHARE >= recorded

    private fun edge(): HealthEdge {
        val isEntering = !isLoggedDegraded && degraded()
        val isLeaving = isLoggedDegraded && faulty * RECOVERED_SHARE < recorded
        if (isEntering || isLeaving) isLoggedDegraded = isEntering
        return HealthEdge.Degraded.takeIf { isEntering } ?: HealthEdge.Recovered.takeIf { isLeaving } ?: HealthEdge.None
    }
}
