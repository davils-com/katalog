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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.internal.disk.TimesChange
import kotlin.time.Instant

private const val EPOCH_SECONDS: Long = 11_644_473_600
private const val TICKS_PER_SECOND: Long = 10_000_000
private const val NANOS_PER_TICK: Long = 100
private const val MAX_SECONDS: Long = Long.MAX_VALUE / TICKS_PER_SECOND - 1
private const val KEEP: Long = 0

internal object NtTicks {
    fun instantOf(ticks: Long): Instant {
        val seconds = ticks.floorDiv(TICKS_PER_SECOND) - EPOCH_SECONDS
        val nanos = ticks.mod(TICKS_PER_SECOND) * NANOS_PER_TICK
        return Instant.fromEpochSeconds(epochSeconds = seconds, nanosecondAdjustment = nanos)
    }

    fun ticksOf(time: Instant): Long? {
        val seconds = time.epochSeconds + EPOCH_SECONDS
        val isInside = seconds in 0..MAX_SECONDS
        val ticks = seconds * TICKS_PER_SECOND + time.nanosecondsOfSecond / NANOS_PER_TICK
        return ticks.takeIf { isInside && ticks > KEEP }
    }

    fun timesOf(change: TimesChange): NtTimes? {
        val creation = kept(change.creation)
        val lastAccess = kept(change.lastAccess)
        val lastWrite = kept(change.lastModified)
        val isRepresentable = creation != null && lastAccess != null && lastWrite != null
        if (!isRepresentable) return null
        return NtTimes(creation = creation, lastAccess = lastAccess, lastWrite = lastWrite)
    }

    private fun kept(time: Instant?): Long? = time?.let(::ticksOf) ?: KEEP.takeIf { time == null }
}
