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

package com.davils.katalog.core.mount

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.internal.inDuration
import com.davils.katalog.core.internal.inSetting
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.time.Duration

/**
 * How the watchers of a file system wait before they start a failed watch again: the one backoff of every watcher.
 *
 * The delay before the attempt `n` grows from [initial] by [multiplier] per failure up to [maximum], and a random
 * part, drawn from the entropy of the file system, spreads it between half of it and all of it, so that watchers
 * that failed together do not start together. A watch that ran for at least [maximum] before it failed counts as the
 * first failure again. After [maxConsecutiveFailures] failures in a row the watcher gives up.
 *
 * @property initial the delay after the first failure.
 * @property maximum the longest delay, at most [FileSystemLimits.HARD_TIMEOUT].
 * @property multiplier how much the delay grows per failure, between 1 and 10.
 * @property maxConsecutiveFailures the failures in a row after which the watcher gives up, at most
 * [FileSystemLimits.HARD_RESTART_ATTEMPTS].
 * @since 1.0.0
 */
public class RestartBackoff internal constructor(
    public val initial: Duration,
    public val maximum: Duration,
    public val multiplier: Double,
    public val maxConsecutiveFailures: Int,
) : Validatable {
    private val facts: List<Any> get() = listOf(initial, maximum, multiplier, maxConsecutiveFailures)

    override fun ValidationScope.validate() {
        inDuration(::initial, initial)
        inDuration(::maximum, maximum)
        if (initial > maximum) {
            fail(
                ::maximum,
                "must not be shorter than the initial delay",
                FileSystemViolationCodes.INVALID_DURATION,
            )
        }
        if (multiplier !in 1.0..MAX_MULTIPLIER) {
            fail(::multiplier, "must lie between 1 and $MAX_MULTIPLIER", FileSystemViolationCodes.INVALID_SETTING)
        }
        inSetting(
            property = ::maxConsecutiveFailures,
            value = maxConsecutiveFailures,
            ceiling = FileSystemLimits.HARD_RESTART_ATTEMPTS,
        )
    }

    override fun equals(other: Any?): Boolean = other is RestartBackoff && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "RestartBackoff(initial=$initial, maximum=$maximum, multiplier=$multiplier, " +
        "maxConsecutiveFailures=$maxConsecutiveFailures)"

    /**
     * Holds the default backoff.
     *
     * @since 1.0.0
     */
    public companion object {
        private const val MAX_MULTIPLIER: Double = 10.0

        /**
         * The backoff of a [RestartBackoffBuilder] that changes nothing.
         *
         * @since 1.0.0
         */
        public val DEFAULT: RestartBackoff = RestartBackoffBuilder().build()
    }
}
