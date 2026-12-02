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

package com.davils.katalog.core.limit

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares the [ArchiveLimits] of a file system or of a mount.
 *
 * A builder is used once and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ArchiveLimitsBuilder internal constructor() : ValidatingBuilder<ArchiveLimits>() {
    /**
     * The most entries of one archive, at most [FileSystemLimits.HARD_ARCHIVE_ENTRIES]; 100 000 by default.
     *
     * @since 1.0.0
     */
    public var maxEntries: Int = DEFAULT_MAX_ENTRIES

    /**
     * The most bytes all entries of one archive inflate to, at most [FileSystemLimits.HARD_ARCHIVE_BYTES]; one
     * gibibyte by default.
     *
     * @since 1.0.0
     */
    public var maxUncompressedBytes: Long = DEFAULT_MAX_UNCOMPRESSED_BYTES

    /**
     * The most an entry may inflate relative to its compressed size, at most
     * [FileSystemLimits.HARD_COMPRESSION_RATIO]; 100 by default.
     *
     * @since 1.0.0
     */
    public var maxCompressionRatio: Int = DEFAULT_MAX_COMPRESSION_RATIO

    /**
     * The most archives a path may lie in, at most [FileSystemLimits.HARD_ARCHIVE_NESTING]; 3 by default.
     *
     * @since 1.0.0
     */
    public var maxNesting: Int = DEFAULT_MAX_NESTING

    override fun assemble(): ArchiveLimits = ArchiveLimits(
        maxEntries = maxEntries,
        maxUncompressedBytes = maxUncompressedBytes,
        maxCompressionRatio = maxCompressionRatio,
        maxNesting = maxNesting,
    )

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default of [maxEntries].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_ENTRIES: Int = 100_000

        /**
         * The default of [maxUncompressedBytes].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_UNCOMPRESSED_BYTES: Long = 1L shl 30

        /**
         * The default of [maxCompressionRatio].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_COMPRESSION_RATIO: Int = 100

        /**
         * The default of [maxNesting].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_NESTING: Int = 3
    }
}
