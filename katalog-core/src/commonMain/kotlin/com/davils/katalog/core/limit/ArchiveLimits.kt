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

import com.davils.katalog.core.internal.inLimit
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * The bounds an archive is held to while a provider of the archive module reads it: how many entries it may have,
 * how many bytes it may inflate to, how far one entry may be compressed and how deep archives may nest.
 *
 * Every opener receives these limits and refuses an archive that breaks one with
 * [com.davils.katalog.core.file.FileFailure.LimitExceeded] before it inflates more than the limit allows.
 *
 * @property maxEntries the most entries of one archive.
 * @property maxUncompressedBytes the most bytes all entries of one archive inflate to.
 * @property maxCompressionRatio the most an entry may inflate relative to its compressed size.
 * @property maxNesting the most archives a path may lie in.
 * @since 1.0.0
 */
public class ArchiveLimits internal constructor(
    public val maxEntries: Int,
    public val maxUncompressedBytes: Long,
    public val maxCompressionRatio: Int,
    public val maxNesting: Int,
) : Validatable {
    private val facts: List<Any> get() = listOf(maxEntries, maxUncompressedBytes, maxCompressionRatio, maxNesting)

    override fun ValidationScope.validate() {
        inLimit(
            property = ::maxEntries,
            value = maxEntries.toLong(),
            ceiling = FileSystemLimits.HARD_ARCHIVE_ENTRIES.toLong(),
        )
        inLimit(
            property = ::maxUncompressedBytes,
            value = maxUncompressedBytes,
            ceiling = FileSystemLimits.HARD_ARCHIVE_BYTES,
        )
        inLimit(
            property = ::maxCompressionRatio,
            value = maxCompressionRatio.toLong(),
            ceiling = FileSystemLimits.HARD_COMPRESSION_RATIO.toLong(),
        )
        inLimit(
            property = ::maxNesting,
            value = maxNesting.toLong(),
            ceiling = FileSystemLimits.HARD_ARCHIVE_NESTING.toLong(),
        )
    }

    override fun equals(other: Any?): Boolean = other is ArchiveLimits && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "ArchiveLimits(maxEntries=$maxEntries, " +
        "maxUncompressedBytes=$maxUncompressedBytes, maxCompressionRatio=$maxCompressionRatio, maxNesting=$maxNesting)"

    /**
     * Holds the default limits.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The limits of an [ArchiveLimitsBuilder] that changes nothing.
         *
         * @since 1.0.0
         */
        public val DEFAULT: ArchiveLimits = ArchiveLimitsBuilder().build()
    }
}
