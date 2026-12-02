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

package com.davils.katalog.web

/**
 * How much of the storage of the origin is used, as `navigator.storage.estimate()` reports it.
 *
 * Browsers round both numbers and may report a quota below what they would grant, so they are estimates for display
 * and planning, never a guarantee that a write fits.
 *
 * @property usedBytes the bytes the origin uses in all its storage, not only the origin private file system.
 * @property quotaBytes the bytes the browser grants the origin.
 * @since 1.0.0
 */
public class OpfsUsage internal constructor(public val usedBytes: Long, public val quotaBytes: Long) {
    private val facts: List<Long> get() = listOf(usedBytes, quotaBytes)

    /**
     * Returns the bytes left below the quota, never negative.
     *
     * @return the remaining bytes.
     * @since 1.0.0
     */
    public fun remainingBytes(): Long = (quotaBytes - usedBytes).coerceAtLeast(0)

    override fun equals(other: Any?): Boolean = other is OpfsUsage && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "OpfsUsage(usedBytes=$usedBytes, quotaBytes=$quotaBytes)"
}
