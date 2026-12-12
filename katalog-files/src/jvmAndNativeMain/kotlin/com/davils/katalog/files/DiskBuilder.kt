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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource

/**
 * Declares the [DiskConfiguration] of a [Disk]; used through the block of [Disk].
 *
 * @since 2.0.0
 */
@DavilsDsl
public class DiskBuilder internal constructor(private val context: CoroutineContext) :
    ValidatingBuilder<DiskConfiguration>() {
    /**
     * The bounds of every operation; [DiskLimits.DEFAULT] by default, declared with [limits].
     *
     * @since 2.0.0
     */
    public var limits: DiskLimits = DiskLimits.DEFAULT

    /**
     * How locks wait; [LockPolicy.DEFAULT] by default, declared with [locks].
     *
     * @since 2.0.0
     */
    public var locks: LockPolicy = LockPolicy.DEFAULT

    /**
     * Whether the JVM runs on the native library; [NativeUse.Prefer] by default.
     *
     * @since 2.0.0
     */
    public var native: NativeUse = NativeUse.Prefer

    /**
     * The time source the waits of locks are measured with; the monotonic clock by default, the test scheduler in
     * tests.
     *
     * @since 2.0.0
     */
    public var timeSource: TimeSource = TimeSource.Monotonic

    /**
     * Declares the limits, such as `limits { maxReadSize = 64.mebibytes }`.
     *
     * @param block declares the limits.
     * @since 2.0.0
     */
    public fun limits(block: DiskLimitsBuilder.() -> Unit) {
        limits = nested(DiskLimitsBuilder(), ::limits, block) ?: return
    }

    /**
     * Declares how locks wait, such as `locks { timeout = 30.seconds }`.
     *
     * @param block declares the lock policy.
     * @since 2.0.0
     */
    public fun locks(block: LockPolicyBuilder.() -> Unit) {
        locks = nested(LockPolicyBuilder(), ::locks, block) ?: return
    }

    override fun assemble(): DiskConfiguration = DiskConfiguration(
        context = context,
        limits = limits,
        locks = locks,
        native = native,
        timeSource = timeSource,
    )
}
