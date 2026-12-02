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

/**
 * Declares the [Rotation] of an [Appender].
 *
 * A builder is used once and is not safe to share between threads.
 *
 * @since 1.1.0
 */
@DavilsDsl
public class RotationBuilder internal constructor() : ValidatingBuilder<Rotation>() {
    /**
     * The size a file may reach before the next append rotates it; ten mebibytes by default.
     *
     * @since 1.1.0
     */
    public var maxSize: Long = DEFAULT_MAX_SIZE

    /**
     * How many rotated files are kept; 5 by default.
     *
     * @since 1.1.0
     */
    public var keep: Int = DEFAULT_KEEP

    override fun assemble(): Rotation = Rotation(maxSize = maxSize, keep = keep)

    /**
     * Holds the defaults.
     *
     * @since 1.1.0
     */
    public companion object {
        /**
         * The default of [maxSize].
         *
         * @since 1.1.0
         */
        public const val DEFAULT_MAX_SIZE: Long = 10L shl 20

        /**
         * The default of [keep].
         *
         * @since 1.1.0
         */
        public const val DEFAULT_KEEP: Int = 5
    }
}
