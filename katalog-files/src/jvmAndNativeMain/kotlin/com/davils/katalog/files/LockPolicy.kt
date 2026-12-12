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
import kotlin.time.Duration

/**
 * How the locks of a [Disk] wait, declared in `locks { }` of [Disk].
 *
 * Every wait for a lock is bounded: [DiskFile.withLock], [DiskFile.update] and [FileChannel.lock] give up with
 * [FileError.Timeout] once another holder kept the lock for [timeout], polling every [pollInterval].
 *
 * @property timeout how long a lock waits for another holder at most.
 * @property pollInterval how long a waiting lock sleeps between two attempts.
 * @since 2.0.0
 */
public class LockPolicy internal constructor(
    public val timeout: Duration,
    public val pollInterval: Duration,
) : Validatable {
    override fun ValidationScope.validate() {
        val isValid = timeout.isPositive() && pollInterval.isPositive() && pollInterval <= timeout
        if (!isValid) {
            fail(
                ::pollInterval,
                "must be positive and no longer than the lock timeout",
                DiskViolationCodes.INVALID_LOCK_TIMING,
            )
        }
    }

    override fun equals(other: Any?): Boolean =
        other is LockPolicy && timeout == other.timeout && pollInterval == other.pollInterval

    override fun hashCode(): Int = 31 * timeout.hashCode() + pollInterval.hashCode()

    override fun toString(): String = "LockPolicy(timeout=$timeout, pollInterval=$pollInterval)"

    /**
     * Holds the default policy.
     *
     * @since 2.0.0
     */
    public companion object {
        /**
         * The policy of a `locks { }` block that changes nothing: 30 seconds, polled every 10 milliseconds.
         *
         * @since 2.0.0
         */
        public val DEFAULT: LockPolicy = LockPolicyBuilder().build()
    }
}
