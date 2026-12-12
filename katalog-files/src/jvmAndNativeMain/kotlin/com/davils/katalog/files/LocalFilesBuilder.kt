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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Declares a [LocalFilesConfiguration]; used through [localFiles].
 *
 * @since 2.0.0
 */
@DavilsDsl
public class LocalFilesBuilder internal constructor(private val context: CoroutineContext) :
    ValidatingBuilder<LocalFilesConfiguration>() {
    /**
     * The largest file that a read of a whole file reads, in bytes; [FilesLimits.DEFAULT_MAX_READ_SIZE] by default.
     *
     * @since 2.0.0
     */
    public var maxReadSize: Int = FilesLimits.DEFAULT_MAX_READ_SIZE

    /**
     * The most entries a listing returns; [FilesLimits.DEFAULT_MAX_LIST_ENTRIES] by default.
     *
     * @since 2.0.0
     */
    public var maxListEntries: Int = FilesLimits.DEFAULT_MAX_LIST_ENTRIES

    /**
     * How deep a walk descends; [FilesLimits.DEFAULT_MAX_WALK_DEPTH] by default.
     *
     * @since 2.0.0
     */
    public var maxWalkDepth: Int = FilesLimits.DEFAULT_MAX_WALK_DEPTH

    /**
     * The most entries a walk reaches; [FilesLimits.DEFAULT_MAX_WALK_ENTRIES] by default.
     *
     * @since 2.0.0
     */
    public var maxWalkEntries: Int = FilesLimits.DEFAULT_MAX_WALK_ENTRIES

    /**
     * The most changes a watch queues before it reports an overflow; [FilesLimits.DEFAULT_WATCH_CAPACITY] by default.
     *
     * @since 2.0.0
     */
    public var watchCapacity: Int = FilesLimits.DEFAULT_WATCH_CAPACITY

    /**
     * How long a lock waits for another holder at most; 30 seconds by default.
     *
     * @since 2.0.0
     */
    public var lockTimeout: Duration = 30.seconds

    /**
     * How long a waiting lock sleeps between two attempts; 10 milliseconds by default.
     *
     * @since 2.0.0
     */
    public var lockPollInterval: Duration = 10.milliseconds

    /**
     * The time source the waits of locks are measured with; the monotonic clock by default, the test scheduler in
     * tests.
     *
     * @since 2.0.0
     */
    public var timeSource: TimeSource = TimeSource.Monotonic

    override fun assemble(): LocalFilesConfiguration = LocalFilesConfiguration(
        context = context,
        maxReadSize = maxReadSize,
        maxListEntries = maxListEntries,
        maxWalkDepth = maxWalkDepth,
        maxWalkEntries = maxWalkEntries,
        watchCapacity = watchCapacity,
        lockTimeout = lockTimeout,
        lockPollInterval = lockPollInterval,
        timeSource = timeSource,
    )
}
