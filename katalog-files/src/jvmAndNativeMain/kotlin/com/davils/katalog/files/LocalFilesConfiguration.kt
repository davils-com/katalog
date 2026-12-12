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

package com.davils.katalog.files

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KProperty0
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * The validated configuration of a [LocalFiles], built by [localFiles].
 *
 * @property context the context every blocking call of the operating system runs in, such as `Dispatchers.IO`;
 * Katalog never chooses a dispatcher of its own.
 * @property maxReadSize the largest file that a read of a whole file reads, in bytes.
 * @property maxListEntries the most entries a listing returns.
 * @property maxWalkDepth how deep a walk descends.
 * @property maxWalkEntries the most entries a walk reaches.
 * @property watchCapacity the most changes a watch queues before it reports an overflow.
 * @property lockTimeout how long a lock waits for another holder at most.
 * @property lockPollInterval how long a waiting lock sleeps between two attempts.
 * @property timeSource the time source the waits of locks are measured with.
 * @since 2.0.0
 */
public class LocalFilesConfiguration internal constructor(
    public val context: CoroutineContext,
    public val maxReadSize: Int,
    public val maxListEntries: Int,
    public val maxWalkDepth: Int,
    public val maxWalkEntries: Int,
    public val watchCapacity: Int,
    public val lockTimeout: Duration,
    public val lockPollInterval: Duration,
    public val timeSource: TimeSource,
) : Validatable {
    private val facts: List<Any>
        get() = listOf(
            context,
            maxReadSize,
            maxListEntries,
            maxWalkDepth,
            maxWalkEntries,
            watchCapacity,
            lockTimeout,
            lockPollInterval,
            timeSource,
        )

    override fun ValidationScope.validate() {
        checkRange(::maxReadSize, FilesLimits.MAX_READ_SIZE)
        checkRange(::maxListEntries, FilesLimits.MAX_LIST_ENTRIES)
        checkRange(::maxWalkDepth, FilesLimits.MAX_WALK_DEPTH)
        checkRange(::maxWalkEntries, FilesLimits.MAX_WALK_ENTRIES)
        checkRange(::watchCapacity, FilesLimits.MAX_WATCH_CAPACITY)
        val isTimingValid = lockTimeout.isPositive() && lockPollInterval.isPositive() && lockPollInterval <= lockTimeout
        if (!isTimingValid) {
            fail(
                ::lockPollInterval,
                "must be positive and no longer than the lock timeout",
                FilesViolationCodes.INVALID_LOCK_TIMING,
            )
        }
    }

    private fun ValidationScope.checkRange(property: KProperty0<Int>, bound: Int) {
        if (property.get() !in 1..bound) {
            fail(
                property,
                "must lie between 1 and $bound",
                FilesViolationCodes.LIMIT_OUT_OF_RANGE,
            )
        }
    }

    override fun equals(other: Any?): Boolean = other is LocalFilesConfiguration && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String =
        "LocalFilesConfiguration(maxReadSize=$maxReadSize, maxListEntries=$maxListEntries, " +
            "maxWalkDepth=$maxWalkDepth, maxWalkEntries=$maxWalkEntries, watchCapacity=$watchCapacity, " +
            "lockTimeout=$lockTimeout, lockPollInterval=$lockPollInterval)"
}
