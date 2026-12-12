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

/**
 * The defaults and the upper bounds of the limits of a [LocalFilesConfiguration].
 *
 * A configured limit beyond its bound is refused when the configuration is built. Raising a bound is a compatible
 * change, lowering one a breaking change.
 *
 * @since 2.0.0
 */
public object FilesLimits {
    /**
     * The largest file [readBytes] and [readText] read by default: 64 MiB.
     *
     * @since 2.0.0
     */
    public const val DEFAULT_MAX_READ_SIZE: Int = 67_108_864

    /**
     * The largest file any read of a whole file may be configured for, the largest array the JVM allocates.
     *
     * @since 2.0.0
     */
    public const val MAX_READ_SIZE: Int = Int.MAX_VALUE - 8

    /**
     * The most entries [list] returns by default.
     *
     * @since 2.0.0
     */
    public const val DEFAULT_MAX_LIST_ENTRIES: Int = 100_000

    /**
     * The most entries a listing may be configured for.
     *
     * @since 2.0.0
     */
    public const val MAX_LIST_ENTRIES: Int = 10_000_000

    /**
     * How deep [walk] descends by default.
     *
     * @since 2.0.0
     */
    public const val DEFAULT_MAX_WALK_DEPTH: Int = 64

    /**
     * How deep a walk may be configured to descend.
     *
     * @since 2.0.0
     */
    public const val MAX_WALK_DEPTH: Int = 4_096

    /**
     * The most entries [walk] reaches by default.
     *
     * @since 2.0.0
     */
    public const val DEFAULT_MAX_WALK_ENTRIES: Int = 1_000_000

    /**
     * The most entries a walk may be configured to reach.
     *
     * @since 2.0.0
     */
    public const val MAX_WALK_ENTRIES: Int = 10_000_000

    /**
     * The most changes a watch queues by default before it reports [WatchEvent.Overflow].
     *
     * @since 2.0.0
     */
    public const val DEFAULT_WATCH_CAPACITY: Int = 4_096

    /**
     * The most changes a watch may be configured to queue.
     *
     * @since 2.0.0
     */
    public const val MAX_WATCH_CAPACITY: Int = 1_048_576

    /**
     * The most locks one process holds through all its [LocalFiles] together.
     *
     * @since 2.0.0
     */
    public const val MAX_LOCKS: Int = 4_096

    /**
     * The most names [LocalFiles.createTempFile] and [LocalFiles.createTempDirectory] try before they give up.
     *
     * @since 2.0.0
     */
    public const val MAX_TEMPORARY_ATTEMPTS: Int = 16

    /**
     * The longest prefix or suffix of a temporary name.
     *
     * @since 2.0.0
     */
    public const val MAX_TEMPORARY_AFFIX_LENGTH: Int = 64

    /**
     * The size of the buffer [LocalFiles.copy] and [mismatch] move content through.
     *
     * @since 2.0.0
     */
    public const val COPY_BUFFER_SIZE: Int = 65_536
}
