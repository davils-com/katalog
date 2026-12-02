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

package com.davils.katalog.core.memory

import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.limit.FileLimitsBuilder
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Clock

/**
 * Declares a [MemoryProvider].
 *
 * A builder is used once, inside [memoryProvider], and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class MemoryProviderBuilder internal constructor() : ValidatingBuilder<MemoryProviderConfiguration>() {
    /**
     * The clock of the times of change; [Clock.System] by default.
     *
     * @since 1.0.0
     */
    public var clock: Clock = Clock.System

    /**
     * The owner every entry reports; the user `katalog` by default.
     *
     * @since 1.0.0
     */
    public var owner: FileOwner = FileOwner(DEFAULT_USER)

    /**
     * The most bytes of one file, whatever a write asks for; 64 mebibytes by default.
     *
     * @since 1.0.0
     */
    public var maxFileSize: Long = FileLimitsBuilder.DEFAULT_MAX_FILE_SIZE

    /**
     * The most bytes of all files together; 256 mebibytes by default.
     *
     * @since 1.0.0
     */
    public var maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES

    /**
     * The most entries, the root included; 100 000 by default.
     *
     * @since 1.0.0
     */
    public var maxNodes: Int = DEFAULT_MAX_NODES

    /**
     * How many hints a watcher of the provider may lag behind before it receives a resynchronisation; 256 by default.
     *
     * @since 1.0.0
     */
    public var hintCapacity: Int = DEFAULT_HINT_CAPACITY

    override fun assemble(): MemoryProviderConfiguration = MemoryProviderConfiguration(
        clock = clock,
        owner = owner,
        maxFileSize = maxFileSize,
        maxTotalBytes = maxTotalBytes,
        maxNodes = maxNodes,
        hintCapacity = hintCapacity,
    )

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The name of the default owner.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_USER: String = "katalog"

        /**
         * The default of [maxTotalBytes].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_TOTAL_BYTES: Long = 256L shl 20

        /**
         * The default of [maxNodes].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_NODES: Int = 100_000

        /**
         * The default of [hintCapacity].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_HINT_CAPACITY: Int = 256
    }
}
