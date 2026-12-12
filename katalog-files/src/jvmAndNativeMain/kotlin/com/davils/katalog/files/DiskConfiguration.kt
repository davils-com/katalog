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
import kotlin.time.TimeSource

/**
 * The validated configuration of a [Disk], declared by the block of [Disk].
 *
 * @property context the context every blocking call of the operating system runs in, such as `Dispatchers.IO`;
 * Katalog never chooses a dispatcher of its own.
 * @property limits the bounds of every operation.
 * @property locks how locks wait.
 * @property native whether the JVM runs on the native library.
 * @property timeSource the time source the waits of locks are measured with.
 * @since 2.0.0
 */
public class DiskConfiguration internal constructor(
    public val context: CoroutineContext,
    public val limits: DiskLimits,
    public val locks: LockPolicy,
    public val native: NativeUse,
    public val timeSource: TimeSource,
) : Validatable {
    private val facts: List<Any> get() = listOf(context, limits, locks, native, timeSource)

    override fun ValidationScope.validate() {
        within(::limits) { with(limits) { validate() } }
        within(::locks) { with(locks) { validate() } }
    }

    override fun equals(other: Any?): Boolean = other is DiskConfiguration && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "DiskConfiguration(limits=$limits, locks=$locks, native=$native)"
}
