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
 * The bounds the operations of a file system or of one mount are held to.
 *
 * Every limit is checked while the operation runs, before work that grows past it: a read or a write stops at
 * [maxFileSize] bytes, a listing with more than [maxEntries] entries is refused before the snapshot takes it, and a
 * recursive copy, move or deletion stops after [maxOperationEntries] entries or [maxOperationBytes] bytes. A broken
 * limit is reported as [com.davils.katalog.core.file.FileFailure.LimitExceeded] and as an event; nothing is
 * truncated silently.
 *
 * @property maxFileSize the most bytes of a file that is read or written, a file grown by an append included.
 * @property maxEntries the most entries of one listing.
 * @property maxDepth the most names of a path.
 * @property maxPathLength the most characters of the text of a path.
 * @property maxOperationEntries the most entries one recursive operation or walk visits.
 * @property maxOperationBytes the most bytes one recursive copy or move copies.
 * @property archive the limits of the archives a path lies in.
 * @property maxLineLength the most bytes of one line that `lines`, `follow` and `appendLine` accept, the line break
 * not counted; since 1.1.0.
 * @since 1.0.0
 */
public class FileLimits internal constructor(
    public val maxFileSize: Long,
    public val maxEntries: Int,
    public val maxDepth: Int,
    public val maxPathLength: Int,
    public val maxOperationEntries: Int,
    public val maxOperationBytes: Long,
    public val archive: ArchiveLimits,
    public val maxLineLength: Int,
) : Validatable {
    private val facts: List<Any>
        get() = listOf(
            maxFileSize,
            maxEntries,
            maxDepth,
            maxPathLength,
            maxOperationEntries,
            maxOperationBytes,
            archive,
            maxLineLength,
        )

    override fun ValidationScope.validate() {
        inLimit(property = ::maxFileSize, value = maxFileSize, ceiling = FileSystemLimits.HARD_MAX_FILE_SIZE)
        inLimit(
            property = ::maxEntries,
            value = maxEntries.toLong(),
            ceiling = FileSystemLimits.HARD_MAX_ENTRIES.toLong(),
        )
        inLimit(property = ::maxDepth, value = maxDepth.toLong(), ceiling = FileSystemLimits.MAX_DEPTH.toLong())
        inLimit(
            property = ::maxPathLength,
            value = maxPathLength.toLong(),
            ceiling = FileSystemLimits.MAX_PATH_LENGTH.toLong(),
        )
        inLimit(
            property = ::maxOperationEntries,
            value = maxOperationEntries.toLong(),
            ceiling = FileSystemLimits.HARD_MAX_OPERATION_ENTRIES.toLong(),
        )
        inLimit(
            property = ::maxOperationBytes,
            value = maxOperationBytes,
            ceiling = FileSystemLimits.HARD_MAX_OPERATION_BYTES,
        )
        inLimit(
            property = ::maxLineLength,
            value = maxLineLength.toLong(),
            ceiling = FileSystemLimits.HARD_MAX_LINE_LENGTH.toLong(),
        )
    }

    override fun equals(other: Any?): Boolean = other is FileLimits && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "FileLimits(maxFileSize=$maxFileSize, maxEntries=$maxEntries, " +
        "maxDepth=$maxDepth, maxPathLength=$maxPathLength, maxOperationEntries=$maxOperationEntries, " +
        "maxOperationBytes=$maxOperationBytes, archive=$archive, maxLineLength=$maxLineLength)"

    /**
     * Holds the default limits.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The limits of a [FileLimitsBuilder] that changes nothing.
         *
         * @since 1.0.0
         */
        public val DEFAULT: FileLimits = FileLimitsBuilder().build()
    }
}
