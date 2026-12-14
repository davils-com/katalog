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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.core.size.DataSize
import com.davils.kore.core.size.gibibytes
import com.davils.kore.core.size.mebibytes

/**
 * Declares the [ZipLimits] a ZIP archive is read under, beyond the archive limits of the file system.
 *
 * Every limit starts at a default that suits the archives of an application, such as its JAR files, and may be
 * lowered freely or raised up to its hard ceiling in [ZipLimits]. A builder is used once, inside [zipLimits], and is
 * not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ZipLimitsBuilder internal constructor() : ValidatingBuilder<ZipLimits>() {
    /**
     * The largest central directory of one archive, which is held in memory while the archive is indexed; 64 MiB by
     * default, at most [ZipLimits.HARD_MAX_CENTRAL_DIRECTORY_SIZE].
     *
     * @since 1.0.0
     */
    public var maxCentralDirectorySize: DataSize = 64.mebibytes

    /**
     * The longest name of an entry in UTF-16 code units; `4_096` by default, at most
     * [ZipLimits.HARD_MAX_NAME_LENGTH]. A longer name is skipped as [UnsafeEntryReason.NameTooLong].
     *
     * @since 1.0.0
     */
    public var maxNameLength: Int = DEFAULT_MAX_NAME_LENGTH

    /**
     * The longest segment of the name of an entry in UTF-16 code units; `255` by default, which is also
     * [ZipLimits.HARD_MAX_SEGMENT_LENGTH]. A longer segment is skipped as [UnsafeEntryReason.SegmentTooLong].
     *
     * @since 1.0.0
     */
    public var maxSegmentLength: Int = ZipLimits.HARD_MAX_SEGMENT_LENGTH

    /**
     * The largest entry one read may produce; 2 GiB by default, at most [ZipLimits.HARD_MAX_ENTRY_SIZE]. A read of a
     * larger entry is refused before it starts.
     *
     * @since 1.0.0
     */
    public var maxEntrySize: DataSize = DEFAULT_MAX_ENTRY_GIBIBYTES.gibibytes

    /**
     * The most bytes all reads of one opened archive may produce together, over its lifetime; 64 GiB by default, at
     * most [ZipLimits.HARD_MAX_TOTAL_INFLATED_SIZE]. The read that crosses it stops at the limit.
     *
     * @since 1.0.0
     */
    public var maxTotalInflatedSize: DataSize = DEFAULT_MAX_TOTAL_INFLATED_GIBIBYTES.gibibytes

    /**
     * The largest deflated entry that is inflated into memory when a part of it is read, such as an archive nested
     * in an archive, which is read at random places; 16 MiB by default, at most
     * [ZipLimits.HARD_MAX_IN_MEMORY_SIZE]. A larger deflated entry can only be read whole, from its start to its end.
     * Every open archive keeps at most one such entry, so the memory a file system spends on them is bounded by this
     * size times its `maxOpenArchives`.
     *
     * @since 1.0.0
     */
    public var maxInMemorySize: DataSize = DEFAULT_MAX_IN_MEMORY_MEBIBYTES.mebibytes

    /**
     * The longest text of a JAR manifest in UTF-16 code units; `1_048_576` by default, at most
     * [ZipLimits.HARD_MAX_MANIFEST_LENGTH].
     *
     * `FileSystem.manifest` reads at most three bytes for every unit of it and fails with `FileFailure.LimitExceeded`
     * past that budget; a manifest within the budget whose decoded text is longer than this is
     * `FileFailure.Corrupt`.
     *
     * @since 1.0.0
     */
    public var maxManifestLength: Int = DEFAULT_MAX_MANIFEST_LENGTH

    /**
     * The most sections of a JAR manifest, the main section included; `8_192` by default, at most
     * [ZipLimits.HARD_MAX_MANIFEST_SECTIONS].
     *
     * @since 1.0.0
     */
    public var maxManifestSections: Int = DEFAULT_MAX_MANIFEST_SECTIONS

    /**
     * The most attributes of one section of a JAR manifest; `1_024` by default, at most
     * [ZipLimits.HARD_MAX_MANIFEST_ATTRIBUTES].
     *
     * @since 1.0.0
     */
    public var maxManifestAttributes: Int = DEFAULT_MAX_MANIFEST_ATTRIBUTES

    override fun assemble(): ZipLimits = ZipLimits(this)

    private companion object {
        private const val DEFAULT_MAX_NAME_LENGTH: Int = 4_096
        private const val DEFAULT_MAX_ENTRY_GIBIBYTES: Int = 2
        private const val DEFAULT_MAX_TOTAL_INFLATED_GIBIBYTES: Int = 64
        private const val DEFAULT_MAX_IN_MEMORY_MEBIBYTES: Int = 16
        private const val DEFAULT_MAX_MANIFEST_LENGTH: Int = 1_048_576
        private const val DEFAULT_MAX_MANIFEST_SECTIONS: Int = 8_192
        private const val DEFAULT_MAX_MANIFEST_ATTRIBUTES: Int = 1_024
    }
}
