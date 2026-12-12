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

import com.davils.kore.core.size.DataSize
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.reflect.KProperty0

/**
 * The bounds every operation of a [Disk] is held to, declared in `limits { }` of [Disk].
 *
 * Every limit is checked before the work that grows past it, and again while it runs: a read of a whole file is
 * refused before it reads when the file is longer than [maxReadSize] and stops should the file grow, a listing is
 * refused beyond [maxListEntries], a walk, a copy, a deletion and a mirror of a tree stop at [maxWalkDepth] levels and
 * [maxWalkEntries] entries, a line of [DiskFile.lines] and [DiskFile.follow] longer than [maxLineLength] is refused
 * and a watch reports [Change.Overflow] past [watchCapacity] changes. A broken limit fails with
 * [FileError.LimitExceeded]; nothing is truncated silently.
 *
 * @property maxReadSize the largest file a read of a whole file reads, such as [DiskFile.readText].
 * @property maxListEntries the most entries one listing of a directory returns.
 * @property maxWalkDepth how many levels below its start a walk descends at most.
 * @property maxWalkEntries the most entries one walk, copy, deletion, mirror or size of a tree visits.
 * @property maxLineLength the longest line a reader of lines accepts, its line break not counted.
 * @property watchCapacity the most changes a watch queues before it reports an overflow.
 * @since 2.0.0
 */
public class DiskLimits internal constructor(
    public val maxReadSize: DataSize,
    public val maxListEntries: Int,
    public val maxWalkDepth: Int,
    public val maxWalkEntries: Int,
    public val maxLineLength: DataSize,
    public val watchCapacity: Int,
) : Validatable {
    private val facts: List<Any>
        get() = listOf(maxReadSize, maxListEntries, maxWalkDepth, maxWalkEntries, maxLineLength, watchCapacity)

    internal val readLimit: Int get() = maxReadSize.bytes.toInt()

    internal val lineLimit: Int get() = maxLineLength.bytes.toInt()

    override fun ValidationScope.validate() {
        checkRange(property = ::maxReadSize, value = maxReadSize.bytes, bound = MAX_READ_SIZE.toLong())
        checkRange(property = ::maxListEntries, value = maxListEntries.toLong(), bound = MAX_LIST_ENTRIES.toLong())
        checkRange(property = ::maxWalkDepth, value = maxWalkDepth.toLong(), bound = MAX_WALK_DEPTH.toLong())
        checkRange(property = ::maxWalkEntries, value = maxWalkEntries.toLong(), bound = MAX_WALK_ENTRIES.toLong())
        checkRange(property = ::maxLineLength, value = maxLineLength.bytes, bound = MAX_LINE_LENGTH.toLong())
        checkRange(property = ::watchCapacity, value = watchCapacity.toLong(), bound = MAX_WATCH_CAPACITY.toLong())
    }

    private fun ValidationScope.checkRange(property: KProperty0<Any>, value: Long, bound: Long) {
        if (value !in 1..bound) {
            fail(property, "must lie between 1 and $bound", DiskViolationCodes.LIMIT_OUT_OF_RANGE)
        }
    }

    override fun equals(other: Any?): Boolean = other is DiskLimits && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "DiskLimits(maxReadSize=$maxReadSize, maxListEntries=$maxListEntries, " +
        "maxWalkDepth=$maxWalkDepth, maxWalkEntries=$maxWalkEntries, maxLineLength=$maxLineLength, " +
        "watchCapacity=$watchCapacity)"

    /**
     * Holds the defaults and the upper bounds of the limits; raising a bound is a compatible change, lowering one a
     * breaking change.
     *
     * @since 2.0.0
     */
    public companion object {
        /**
         * The largest file a read of a whole file reads by default, in bytes: 64 MiB.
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
         * The most entries a listing returns by default.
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
         * How deep a walk descends by default.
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
         * The most entries a walk visits by default.
         *
         * @since 2.0.0
         */
        public const val DEFAULT_MAX_WALK_ENTRIES: Int = 1_000_000

        /**
         * The most entries a walk may be configured to visit.
         *
         * @since 2.0.0
         */
        public const val MAX_WALK_ENTRIES: Int = 10_000_000

        /**
         * The longest line by default, in bytes: 64 KiB.
         *
         * @since 2.0.0
         */
        public const val DEFAULT_MAX_LINE_LENGTH: Int = 65_536

        /**
         * The longest line that may be configured, in bytes: 16 MiB.
         *
         * @since 2.0.0
         */
        public const val MAX_LINE_LENGTH: Int = 16_777_216

        /**
         * The most changes a watch queues by default before it reports [Change.Overflow].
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
         * The most locks one process holds through all its disks together.
         *
         * @since 2.0.0
         */
        public const val MAX_LOCKS: Int = 4_096

        /**
         * The most names a temporary entry tries before it gives up.
         *
         * @since 2.0.0
         */
        public const val MAX_TEMPORARY_ATTEMPTS: Int = 16

        /**
         * The longest prefix or suffix of the name of a temporary entry.
         *
         * @since 2.0.0
         */
        public const val MAX_TEMPORARY_AFFIX_LENGTH: Int = 64

        /**
         * The size of the buffer that copies, comparisons and streams move content through, in bytes.
         *
         * @since 2.0.0
         */
        public const val COPY_BUFFER_SIZE: Int = 65_536

        /**
         * The limits of a `limits { }` block that changes nothing.
         *
         * @since 2.0.0
         */
        public val DEFAULT: DiskLimits = DiskLimitsBuilder().build()
    }
}
