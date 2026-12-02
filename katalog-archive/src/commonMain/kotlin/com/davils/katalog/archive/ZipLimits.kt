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

package com.davils.katalog.archive

import com.davils.kore.core.size.DataSize
import com.davils.kore.core.size.gibibytes
import com.davils.kore.core.size.tebibytes
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.reflect.KProperty
import kotlin.reflect.KProperty0

/**
 * The limits only a ZIP archive has, declared with [zipLimits] and validated before any archive is read.
 *
 * They add to the archive limits of the file system, `ArchiveLimits` of `katalog-core`, which bound the
 * entries, the declared uncompressed bytes, the compression ratio and the nesting of every archive and which a
 * [ZipOpener] honours as the file system hands them over. A limit is checked before the work that grows with it; an
 * archive or a read beyond a limit is refused, never truncated. Every limit has a hard ceiling, a `HARD_*` constant
 * of the companion, that no declaration may exceed.
 *
 * @since 1.0.0
 */
public class ZipLimits internal constructor(builder: ZipLimitsBuilder) : Validatable {
    /**
     * See [ZipLimitsBuilder.maxCentralDirectorySize].
     *
     * @since 1.0.0
     */
    public val maxCentralDirectorySize: DataSize = builder.maxCentralDirectorySize

    /**
     * See [ZipLimitsBuilder.maxNameLength].
     *
     * @since 1.0.0
     */
    public val maxNameLength: Int = builder.maxNameLength

    /**
     * See [ZipLimitsBuilder.maxSegmentLength].
     *
     * @since 1.0.0
     */
    public val maxSegmentLength: Int = builder.maxSegmentLength

    /**
     * See [ZipLimitsBuilder.maxEntrySize].
     *
     * @since 1.0.0
     */
    public val maxEntrySize: DataSize = builder.maxEntrySize

    /**
     * See [ZipLimitsBuilder.maxTotalInflatedSize].
     *
     * @since 1.0.0
     */
    public val maxTotalInflatedSize: DataSize = builder.maxTotalInflatedSize

    /**
     * See [ZipLimitsBuilder.maxInMemorySize].
     *
     * @since 1.0.0
     */
    public val maxInMemorySize: DataSize = builder.maxInMemorySize

    /**
     * See [ZipLimitsBuilder.maxManifestLength].
     *
     * @since 1.0.0
     */
    public val maxManifestLength: Int = builder.maxManifestLength

    /**
     * See [ZipLimitsBuilder.maxManifestSections].
     *
     * @since 1.0.0
     */
    public val maxManifestSections: Int = builder.maxManifestSections

    /**
     * See [ZipLimitsBuilder.maxManifestAttributes].
     *
     * @since 1.0.0
     */
    public val maxManifestAttributes: Int = builder.maxManifestAttributes

    private val facts: List<Any>
        get() = listOf(
            maxCentralDirectorySize,
            maxNameLength,
            maxSegmentLength,
            maxEntrySize,
            maxTotalInflatedSize,
            maxInMemorySize,
            maxManifestLength,
            maxManifestSections,
            maxManifestAttributes,
        )

    override fun ValidationScope.validate() {
        size(::maxCentralDirectorySize, HARD_MAX_CENTRAL_DIRECTORY_SIZE)
        count(::maxNameLength, HARD_MAX_NAME_LENGTH)
        count(::maxSegmentLength, HARD_MAX_SEGMENT_LENGTH)
        size(::maxEntrySize, HARD_MAX_ENTRY_SIZE)
        size(::maxTotalInflatedSize, HARD_MAX_TOTAL_INFLATED_SIZE)
        size(::maxInMemorySize, HARD_MAX_IN_MEMORY_SIZE)
        count(::maxManifestLength, HARD_MAX_MANIFEST_LENGTH)
        count(::maxManifestSections, HARD_MAX_MANIFEST_SECTIONS)
        count(::maxManifestAttributes, HARD_MAX_MANIFEST_ATTRIBUTES)
        consistent(::maxSegmentLength, maxSegmentLength <= maxNameLength, "is longer than maxNameLength")
        consistent(::maxInMemorySize, maxInMemorySize <= maxEntrySize, "is larger than maxEntrySize")
        consistent(::maxEntrySize, maxEntrySize <= maxTotalInflatedSize, "is larger than maxTotalInflatedSize")
    }

    private fun ValidationScope.count(property: KProperty0<Int>, ceiling: Int) {
        bounded(property = property, value = property.get().toLong(), ceiling = ceiling.toLong())
    }

    private fun ValidationScope.size(property: KProperty0<DataSize>, ceiling: DataSize) {
        bounded(property = property, value = property.get().bytes, ceiling = ceiling.bytes)
    }

    private fun ValidationScope.bounded(property: KProperty<*>, value: Long, ceiling: Long) {
        if (value <= 0L) fail(property, "must be positive", ArchiveViolationCodes.NOT_POSITIVE)
        if (value > ceiling) fail(property, "must not exceed $ceiling", ArchiveViolationCodes.ABOVE_CEILING)
    }

    private fun ValidationScope.consistent(property: KProperty<*>, isConsistent: Boolean, message: String) {
        if (!isConsistent) fail(property, message, ArchiveViolationCodes.INCONSISTENT_LIMITS)
    }

    override fun equals(other: Any?): Boolean = other is ZipLimits && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String =
        "ZipLimits(maxCentralDirectorySize=$maxCentralDirectorySize, maxNameLength=$maxNameLength, " +
            "maxSegmentLength=$maxSegmentLength, maxEntrySize=$maxEntrySize, " +
            "maxTotalInflatedSize=$maxTotalInflatedSize, maxInMemorySize=$maxInMemorySize, " +
            "maxManifestLength=$maxManifestLength, maxManifestSections=$maxManifestSections, " +
            "maxManifestAttributes=$maxManifestAttributes)"

    /**
     * The hard ceilings of every limit and the limits a ZIP archive is read under by default.
     *
     * @since 1.0.0
     */
    public companion object {
        private const val HARD_ENTRY_GIBIBYTES: Int = 256
        private const val HARD_TOTAL_INFLATED_TEBIBYTES: Int = 1_024

        /**
         * The ceiling of [maxNameLength], the longest name a ZIP record can hold.
         *
         * @since 1.0.0
         */
        public const val HARD_MAX_NAME_LENGTH: Int = 65_535

        /**
         * The ceiling and the default of [maxSegmentLength], the longest name of every common file system.
         *
         * @since 1.0.0
         */
        public const val HARD_MAX_SEGMENT_LENGTH: Int = 255

        /**
         * The ceiling of [maxManifestLength].
         *
         * @since 1.0.0
         */
        public const val HARD_MAX_MANIFEST_LENGTH: Int = 16_777_216

        /**
         * The ceiling of [maxManifestSections].
         *
         * @since 1.0.0
         */
        public const val HARD_MAX_MANIFEST_SECTIONS: Int = 65_536

        /**
         * The ceiling of [maxManifestAttributes].
         *
         * @since 1.0.0
         */
        public const val HARD_MAX_MANIFEST_ATTRIBUTES: Int = 16_384

        /**
         * The declared size up to which the compression ratio of an archive is not checked, 1 MiB, so that a small
         * archive of a few repetitive texts is not refused.
         *
         * @since 1.0.0
         */
        public const val MIN_RATIO_CHECKED_SIZE: Long = 1_048_576L

        /**
         * The ceiling of [maxCentralDirectorySize], 1 GiB.
         *
         * @since 1.0.0
         */
        public val HARD_MAX_CENTRAL_DIRECTORY_SIZE: DataSize = 1.gibibytes

        /**
         * The ceiling of [maxEntrySize], 256 GiB.
         *
         * @since 1.0.0
         */
        public val HARD_MAX_ENTRY_SIZE: DataSize = HARD_ENTRY_GIBIBYTES.gibibytes

        /**
         * The ceiling of [maxTotalInflatedSize], 1 PiB.
         *
         * @since 1.0.0
         */
        public val HARD_MAX_TOTAL_INFLATED_SIZE: DataSize = HARD_TOTAL_INFLATED_TEBIBYTES.tebibytes

        /**
         * The ceiling of [maxInMemorySize], 1 GiB.
         *
         * @since 1.0.0
         */
        public val HARD_MAX_IN_MEMORY_SIZE: DataSize = 1.gibibytes

        /**
         * The limits of a builder whose defaults were left as they are.
         *
         * @since 1.0.0
         */
        public val DEFAULT: ZipLimits = ZipLimitsBuilder().build()
    }
}
