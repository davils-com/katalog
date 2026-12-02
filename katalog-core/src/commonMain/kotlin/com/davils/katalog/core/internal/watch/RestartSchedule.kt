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

package com.davils.katalog.core.internal.watch

import com.davils.katalog.core.mount.RestartBackoff
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.backoff.equalJitter
import com.davils.kore.core.backoff.grownDelay
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.random.nextFraction
import kotlin.time.Duration

internal class RestartSchedule(private val backoff: RestartBackoff, private val entropy: Entropy) {
    val maxConsecutiveFailures: Int get() = backoff.maxConsecutiveFailures

    fun delayBefore(attempt: Int): Duration {
        val grown = grownDelay(
            initial = backoff.initial,
            multiplier = backoff.multiplier,
            step = attempt - 1,
            maximum = backoff.maximum,
        )
        return equalJitter(delay = grown, fraction = entropy.nextFraction())
    }

    fun failuresAfter(previous: Int, lifetime: Duration): Int {
        val next = previous + 1
        return 1.takeIf { lifetime >= backoff.maximum } ?: next
    }
}
