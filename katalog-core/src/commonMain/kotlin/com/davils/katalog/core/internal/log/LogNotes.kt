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

package com.davils.katalog.core.internal.log

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

internal const val LOCK_RELEASE_NOTE: Int = 1
internal const val APPENDER_CLOSE_NOTE: Int = 2
internal const val APPENDER_FLUSH_NOTE: Int = 4
internal const val EVENT_BUS_NOTE: Int = 8
internal const val ARCHIVE_CLOSE_NOTE: Int = 16

internal class LogNotes {
    private val written: AtomicInt = AtomicInt(0)
    private val breaches: AtomicLong = AtomicLong(0L)
    private val losses: AtomicLong = AtomicLong(0L)

    fun claim(note: Int): Boolean {
        var seen = written.load()
        while (seen and note == 0) {
            if (written.compareAndSet(expectedValue = seen, newValue = seen or note)) return true
            seen = written.load()
        }
        return false
    }

    fun nextBreach(): Long = breaches.incrementAndFetch()

    fun nextLoss(): Long = losses.incrementAndFetch()
}
