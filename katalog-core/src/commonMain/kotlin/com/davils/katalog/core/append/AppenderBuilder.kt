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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Declares an [Appender].
 *
 * A builder is used once and is not safe to share between threads.
 *
 * @since 1.1.0
 */
@DavilsDsl
public class AppenderBuilder internal constructor() : ValidatingBuilder<AppenderConfiguration>() {
    /**
     * When appended bytes are flushed; [FlushPolicy.Every] [DEFAULT_FLUSH_INTERVAL] by default.
     *
     * @since 1.1.0
     */
    public var flush: FlushPolicy = FlushPolicy.Every(DEFAULT_FLUSH_INTERVAL)

    /**
     * How the file is rotated, or `null` for a file that only grows; `null` by default.
     *
     * @since 1.1.0
     */
    public var rotation: Rotation? = null

    /**
     * Declares the rotation of the file.
     *
     * @param block declares the rotation.
     * @since 1.1.0
     */
    public fun rotation(block: RotationBuilder.() -> Unit) {
        rotation = nested(RotationBuilder(), ::rotation, block) ?: return
    }

    override fun assemble(): AppenderConfiguration = AppenderConfiguration(flush = flush, rotation = rotation)

    /**
     * Holds the defaults.
     *
     * @since 1.1.0
     */
    public companion object {
        /**
         * The interval of the default [flush] policy.
         *
         * @since 1.1.0
         */
        public val DEFAULT_FLUSH_INTERVAL: Duration = 1.seconds
    }
}
