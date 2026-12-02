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

import com.davils.katalog.core.internal.inDuration
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

private const val NONE: String = "none"

/**
 * The declaration of an [Appender].
 *
 * @property flush when appended bytes are flushed.
 * @property rotation how the file is rotated, or `null` for a file that only grows.
 * @since 1.1.0
 */
public class AppenderConfiguration internal constructor(
    public val flush: FlushPolicy,
    public val rotation: Rotation?,
) : Validatable {
    private val facts: List<Any?> get() = listOf(flush, rotation)

    override fun ValidationScope.validate() {
        val every = flush as? FlushPolicy.Every ?: return
        inDuration(::flush, every.interval)
    }

    override fun equals(other: Any?): Boolean = other is AppenderConfiguration && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "AppenderConfiguration(flush=$flush, rotation=${rotation ?: NONE})"
}
