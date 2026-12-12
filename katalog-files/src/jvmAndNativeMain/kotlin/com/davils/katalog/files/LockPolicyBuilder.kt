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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Declares the [LockPolicy] of a [Disk] in its `locks { }` block.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class LockPolicyBuilder internal constructor() : ValidatingBuilder<LockPolicy>() {
    /**
     * How long a lock waits for another holder at most; 30 seconds by default.
     *
     * @since 2.0.0
     */
    public var timeout: Duration = 30.seconds

    /**
     * How long a waiting lock sleeps between two attempts; 10 milliseconds by default, at most [timeout].
     *
     * @since 2.0.0
     */
    public var pollInterval: Duration = 10.milliseconds

    override fun assemble(): LockPolicy = LockPolicy(timeout = timeout, pollInterval = pollInterval)
}
