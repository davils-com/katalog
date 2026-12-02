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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Declares the [RestartBackoff] of the watchers of a file system.
 *
 * A builder is used once and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class RestartBackoffBuilder internal constructor() : ValidatingBuilder<RestartBackoff>() {
    /**
     * The delay after the first failure; 200 milliseconds by default.
     *
     * @since 1.0.0
     */
    public var initial: Duration = DEFAULT_INITIAL

    /**
     * The longest delay; 30 seconds by default.
     *
     * @since 1.0.0
     */
    public var maximum: Duration = DEFAULT_MAXIMUM

    /**
     * How much the delay grows per failure; 2 by default.
     *
     * @since 1.0.0
     */
    public var multiplier: Double = DEFAULT_MULTIPLIER

    /**
     * The failures in a row after which a watcher gives up; 10 by default.
     *
     * @since 1.0.0
     */
    public var maxConsecutiveFailures: Int = DEFAULT_MAX_CONSECUTIVE_FAILURES

    override fun assemble(): RestartBackoff = RestartBackoff(
        initial = initial,
        maximum = maximum,
        multiplier = multiplier,
        maxConsecutiveFailures = maxConsecutiveFailures,
    )

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default of [initial].
         *
         * @since 1.0.0
         */
        public val DEFAULT_INITIAL: Duration = 200.milliseconds

        /**
         * The default of [maximum].
         *
         * @since 1.0.0
         */
        public val DEFAULT_MAXIMUM: Duration = 30.seconds

        /**
         * The default of [multiplier].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MULTIPLIER: Double = 2.0

        /**
         * The default of [maxConsecutiveFailures].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_CONSECUTIVE_FAILURES: Int = 10
    }
}
