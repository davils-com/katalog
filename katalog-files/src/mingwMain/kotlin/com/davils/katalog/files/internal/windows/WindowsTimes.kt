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

@file:OptIn(ExperimentalForeignApi::class)

package com.davils.katalog.files.internal.windows

import kotlinx.cinterop.ExperimentalForeignApi
import platform.windows._FILETIME
import kotlin.time.Instant

internal object WindowsTimes {
    private const val EPOCH_TICKS: Long = 116_444_736_000_000_000
    private const val TICKS_PER_SECOND: Long = 10_000_000
    private const val NANOS_PER_TICK: Long = 100
    private const val LOW_MASK: Long = 0xFFFF_FFFF

    fun instantOf(time: _FILETIME): Instant {
        val high = time.dwHighDateTime.toLong() shl Int.SIZE_BITS
        val ticks = high or time.dwLowDateTime.toLong()
        val sinceEpoch = ticks - EPOCH_TICKS
        val seconds = sinceEpoch.floorDiv(TICKS_PER_SECOND)
        val nanos = sinceEpoch.mod(TICKS_PER_SECOND) * NANOS_PER_TICK
        return Instant.fromEpochSeconds(seconds, nanos)
    }

    fun fill(target: _FILETIME, time: Instant) {
        val ticks = time.epochSeconds * TICKS_PER_SECOND + time.nanosecondsOfSecond / NANOS_PER_TICK + EPOCH_TICKS
        target.dwLowDateTime = (ticks and LOW_MASK).toUInt()
        target.dwHighDateTime = (ticks ushr Int.SIZE_BITS).toUInt()
    }
}
