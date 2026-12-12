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
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val TICKS_PER_SECOND: Long = 10_000_000
private const val EPOCH_TICKS: Long = 116_444_736_000_000_000
private const val NANOS: Int = 123_456_700
private const val BEFORE_1601: Long = -11_644_473_601
private const val AFTER_30828: Long = 910_692_740_000
private const val NANOS_PER_TICK: Int = 100

class NtTicksTest : FunSpec({
    context("converting times") {
        test("converts in both directions with a precision of 100 nanoseconds") {
            val time = Instant.fromEpochSeconds(epochSeconds = 1, nanosecondAdjustment = NANOS)

            val ticks = checkNotNull(NtTicks.ticksOf(time))

            ticks shouldBe EPOCH_TICKS + TICKS_PER_SECOND + NANOS / NANOS_PER_TICK
            NtTicks.instantOf(ticks) shouldBe time
            NtTicks.instantOf(0) shouldBe Instant.fromEpochSeconds(-EPOCH_TICKS / TICKS_PER_SECOND)
        }

        test("refuses a time before 1601 and after the range of the ticks") {
            NtTicks.ticksOf(Instant.fromEpochSeconds(BEFORE_1601)) shouldBe null
            NtTicks.ticksOf(Instant.fromEpochSeconds(-EPOCH_TICKS / TICKS_PER_SECOND)) shouldBe null
            NtTicks.ticksOf(Instant.fromEpochSeconds(AFTER_30828)) shouldBe null
        }

        test("rounds ticks before 1970 down to the earlier second") {
            NtTicks.instantOf(-1) shouldBe NtTicks.instantOf(0) - NANOS_PER_TICK.nanoseconds
            NtTicks.instantOf(-TICKS_PER_SECOND) shouldBe NtTicks.instantOf(0) - 1.seconds
        }

        test("keeps an absent time and refuses a change with any time it cannot represent") {
            val early = Instant.fromEpochSeconds(BEFORE_1601)
            val kept = TimesChange(lastModified = null, lastAccess = null, creation = null)

            NtTicks.timesOf(kept) shouldBe NtTimes(creation = 0, lastAccess = 0, lastWrite = 0)
            NtTicks.timesOf(TimesChange(lastModified = early, lastAccess = null, creation = null)) shouldBe null
            NtTicks.timesOf(TimesChange(lastModified = null, lastAccess = early, creation = null)) shouldBe null
            NtTicks.timesOf(TimesChange(lastModified = null, lastAccess = null, creation = early)) shouldBe null
        }

        test("never throws for hostile ticks") {
            NtTicks.instantOf(Long.MIN_VALUE)
            NtTicks.instantOf(Long.MAX_VALUE)
        }
    }
})
