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
import com.davils.kore.core.size.DataSize
import com.davils.kore.core.size.bytes

/**
 * Declares the [DiskLimits] of a [Disk] in its `limits { }` block.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class DiskLimitsBuilder internal constructor() : ValidatingBuilder<DiskLimits>() {
    /**
     * The largest file a read of a whole file reads; 64 MiB by default, at most [DiskLimits.MAX_READ_SIZE] bytes.
     *
     * @since 2.0.0
     */
    public var maxReadSize: DataSize = DiskLimits.DEFAULT_MAX_READ_SIZE.bytes

    /**
     * The most entries a listing returns; [DiskLimits.DEFAULT_MAX_LIST_ENTRIES] by default.
     *
     * @since 2.0.0
     */
    public var maxListEntries: Int = DiskLimits.DEFAULT_MAX_LIST_ENTRIES

    /**
     * How deep a walk descends; [DiskLimits.DEFAULT_MAX_WALK_DEPTH] by default.
     *
     * @since 2.0.0
     */
    public var maxWalkDepth: Int = DiskLimits.DEFAULT_MAX_WALK_DEPTH

    /**
     * The most entries a walk, copy, deletion or mirror of a tree visits; [DiskLimits.DEFAULT_MAX_WALK_ENTRIES] by
     * default.
     *
     * @since 2.0.0
     */
    public var maxWalkEntries: Int = DiskLimits.DEFAULT_MAX_WALK_ENTRIES

    /**
     * The longest line a reader of lines accepts; 64 KiB by default, at most [DiskLimits.MAX_LINE_LENGTH] bytes.
     *
     * @since 2.0.0
     */
    public var maxLineLength: DataSize = DiskLimits.DEFAULT_MAX_LINE_LENGTH.bytes

    /**
     * The most changes a watch queues before it reports an overflow; [DiskLimits.DEFAULT_WATCH_CAPACITY] by default.
     *
     * @since 2.0.0
     */
    public var watchCapacity: Int = DiskLimits.DEFAULT_WATCH_CAPACITY

    override fun assemble(): DiskLimits = DiskLimits(
        maxReadSize = maxReadSize,
        maxListEntries = maxListEntries,
        maxWalkDepth = maxWalkDepth,
        maxWalkEntries = maxWalkEntries,
        maxLineLength = maxLineLength,
        watchCapacity = watchCapacity,
    )
}
