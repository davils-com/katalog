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
 * Declares the [FileLimits] of a file system or of a mount.
 *
 * A builder is used once and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class FileLimitsBuilder internal constructor() : ValidatingBuilder<FileLimits>() {
    /**
     * The most bytes of a file that is read or written, at most [FileSystemLimits.HARD_MAX_FILE_SIZE]; 64 mebibytes
     * by default.
     *
     * @since 1.0.0
     */
    public var maxFileSize: Long = DEFAULT_MAX_FILE_SIZE

    /**
     * The most entries of one listing, at most [FileSystemLimits.HARD_MAX_ENTRIES]; 100 000 by default.
     *
     * @since 1.0.0
     */
    public var maxEntries: Int = DEFAULT_MAX_ENTRIES

    /**
     * The most names of a path, at most [FileSystemLimits.MAX_DEPTH]; 64 by default.
     *
     * @since 1.0.0
     */
    public var maxDepth: Int = DEFAULT_MAX_DEPTH

    /**
     * The most characters of the text of a path, at most [FileSystemLimits.MAX_PATH_LENGTH]; 4 096 by default.
     *
     * @since 1.0.0
     */
    public var maxPathLength: Int = DEFAULT_MAX_PATH_LENGTH

    /**
     * The most entries one recursive operation or walk visits, at most
     * [FileSystemLimits.HARD_MAX_OPERATION_ENTRIES]; 1 000 000 by default.
     *
     * @since 1.0.0
     */
    public var maxOperationEntries: Int = DEFAULT_MAX_OPERATION_ENTRIES

    /**
     * The most bytes one recursive copy or move copies, at most [FileSystemLimits.HARD_MAX_OPERATION_BYTES]; four
     * gibibytes by default.
     *
     * @since 1.0.0
     */
    public var maxOperationBytes: Long = DEFAULT_MAX_OPERATION_BYTES

    /**
     * The limits of archives; [ArchiveLimits.DEFAULT] by default.
     *
     * @since 1.0.0
     */
    public var archive: ArchiveLimits = ArchiveLimits.DEFAULT

    /**
     * The most bytes of one line that `lines`, `follow` and `appendLine` accept, the line break not counted, at most
     * [FileSystemLimits.HARD_MAX_LINE_LENGTH]; 64 kibibytes by default.
     *
     * @since 1.1.0
     */
    public var maxLineLength: Int = DEFAULT_MAX_LINE_LENGTH

    /**
     * Declares the limits of archives.
     *
     * @param block declares the limits.
     * @since 1.0.0
     */
    public fun archive(block: ArchiveLimitsBuilder.() -> Unit) {
        archive = nested(ArchiveLimitsBuilder(), ::archive, block) ?: return
    }

    override fun assemble(): FileLimits = FileLimits(
        maxFileSize = maxFileSize,
        maxEntries = maxEntries,
        maxDepth = maxDepth,
        maxPathLength = maxPathLength,
        maxOperationEntries = maxOperationEntries,
        maxOperationBytes = maxOperationBytes,
        archive = archive,
        maxLineLength = maxLineLength,
    )

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default of [maxFileSize].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_FILE_SIZE: Long = 64L shl 20

        /**
         * The default of [maxEntries].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_ENTRIES: Int = 100_000

        /**
         * The default of [maxDepth].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_DEPTH: Int = 64

        /**
         * The default of [maxPathLength].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_PATH_LENGTH: Int = 4_096

        /**
         * The default of [maxOperationEntries].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_OPERATION_ENTRIES: Int = 1_000_000

        /**
         * The default of [maxOperationBytes].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_OPERATION_BYTES: Long = 4L shl 30

        /**
         * The default of [maxLineLength].
         *
         * @since 1.1.0
         */
        public const val DEFAULT_MAX_LINE_LENGTH: Int = 64 shl 10
    }
}
