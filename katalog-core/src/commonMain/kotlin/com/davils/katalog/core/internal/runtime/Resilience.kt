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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.provider.ProviderResult
import com.davils.kontinuity.bulkhead.Bulkhead
import com.davils.kontinuity.bulkhead.BulkheadFullException
import com.davils.kontinuity.bulkhead.BulkheadPermit
import com.davils.kontinuity.bulkhead.bulkhead
import com.davils.kontinuity.core.CallTimeoutException
import com.davils.kontinuity.core.Environment
import com.davils.kontinuity.core.environment
import com.davils.kontinuity.timelimiter.TimeLimiter
import com.davils.kontinuity.timelimiter.TimeoutStrategy
import com.davils.kontinuity.timelimiter.timeLimiter
import com.davils.kore.core.failure.attempted
import kotlin.time.Duration
import kotlin.time.TimeSource

private const val INSTANCE: String = "katalog-mount"
private const val WAITING_PER_CALL: Int = 64

internal class Resilience(val timeout: Duration, concurrency: Int, timeSource: TimeSource.WithComparableMarks) {
    private val environment: Environment = environment { this.timeSource = timeSource }
    private val bulkhead: Bulkhead = bulkhead(INSTANCE, environment) {
        maxConcurrentCalls = concurrency
        maxWaitDuration = timeout
        maxWaitingCalls = minOf(
            a = concurrency * WAITING_PER_CALL,
            b = FileSystemLimits.HARD_CONCURRENCY * WAITING_PER_CALL,
        )
    }
    private val limiter: TimeLimiter = limiterOf(timeout)

    suspend fun <T> call(block: suspend () -> ProviderResult<T>): ProviderResult<T> = callWithin(limiter, block)

    suspend fun <T> callWithin(extra: Duration, block: suspend () -> ProviderResult<T>): ProviderResult<T> =
        callWithin(limiterOf(timeout + extra), block)

    suspend fun <T> timed(block: suspend () -> ProviderResult<T>): ProviderResult<T> {
        val outcome = attempted { limiter.execute { block() } }
        return outcome.getOrElse { cause -> ProviderResult.Failure(failureOf(cause)) }
    }

    suspend fun permit(): ProviderResult<BulkheadPermit> {
        val outcome = attempted { bulkhead.acquirePermission() }
        return outcome.fold(
            onSuccess = { permit -> ProviderResult.Success(permit) },
            onFailure = { cause -> ProviderResult.Failure(failureOf(cause)) },
        )
    }

    fun failureOf(cause: Throwable): FileFailure = FileFailure.Overloaded.takeIf { cause is BulkheadFullException }
        ?: (cause as? CallTimeoutException)?.let { timedOut -> FileFailure.TimedOut(timedOut.timeout) }
        ?: FileFailure.Failed(cause)

    private suspend fun <T> callWithin(
        timeLimiter: TimeLimiter,
        block: suspend () -> ProviderResult<T>,
    ): ProviderResult<T> {
        val outcome = attempted { bulkhead.execute { timeLimiter.execute { block() } } }
        return outcome.getOrElse { cause -> ProviderResult.Failure(failureOf(cause)) }
    }

    private fun limiterOf(limit: Duration): TimeLimiter = timeLimiter(INSTANCE, environment) {
        timeout = limit
        strategy = TimeoutStrategy.Hard
    }
}
