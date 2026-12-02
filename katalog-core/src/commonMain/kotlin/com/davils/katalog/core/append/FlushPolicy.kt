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

package com.davils.katalog.core.append

import kotlin.time.Duration

/**
 * When an [Appender] makes what it appended durable and visible to readers.
 *
 * Whatever the policy, [Appender.flush] flushes at once and [Appender.close] flushes before it releases the file. A
 * crash loses what was appended after the last flush.
 *
 * @since 1.1.0
 */
public sealed interface FlushPolicy {
    /**
     * Flushes at most [interval] after an append, once for every append in that time: few calls to the storage, and
     * at most [interval] of appends lost in a crash.
     *
     * @property interval how long an append may wait for its flush; positive and at most
     * [com.davils.katalog.core.limit.FileSystemLimits.HARD_TIMEOUT].
     * @since 1.1.0
     */
    public class Every(public val interval: Duration) : FlushPolicy {
        private val facts: List<Any> get() = listOf(interval)

        override fun equals(other: Any?): Boolean = other is Every && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the policy with its interval.
         *
         * @return the policy.
         * @since 1.1.0
         */
        override fun toString(): String = "Every($interval)"
    }

    /**
     * Flushes after every append before the append returns: nothing appended is lost in a crash, at the price of one
     * flush per append.
     *
     * @since 1.1.0
     */
    public object EachAppend : FlushPolicy {
        /**
         * Returns the name of the policy.
         *
         * @return the name.
         * @since 1.1.0
         */
        override fun toString(): String = "EachAppend"
    }

    /**
     * Flushes only on [Appender.flush] and [Appender.close].
     *
     * @since 1.1.0
     */
    public object OnClose : FlushPolicy {
        /**
         * Returns the name of the policy.
         *
         * @return the name.
         * @since 1.1.0
         */
        override fun toString(): String = "OnClose"
    }
}
