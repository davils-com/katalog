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

package com.davils.katalog.archive.internal

import com.davils.katalog.archive.ZipLimits
import com.davils.katalog.core.limit.ArchiveLimits

internal data class ReadLimits(
    val maxEntries: Int,
    val maxCentralDirectorySize: Long,
    val maxNameLength: Int,
    val maxSegmentLength: Int,
    val maxTotalDeclaredSize: Long,
    val maxCompressionRatio: Int,
    val maxEntrySize: Long,
    val maxTotalInflatedSize: Long,
    val maxInMemorySize: Long,
) {
    companion object {
        fun of(zip: ZipLimits, archive: ArchiveLimits): ReadLimits = ReadLimits(
            maxEntries = archive.maxEntries,
            maxCentralDirectorySize = zip.maxCentralDirectorySize.bytes,
            maxNameLength = zip.maxNameLength,
            maxSegmentLength = zip.maxSegmentLength,
            maxTotalDeclaredSize = archive.maxUncompressedBytes,
            maxCompressionRatio = archive.maxCompressionRatio,
            maxEntrySize = zip.maxEntrySize.bytes,
            maxTotalInflatedSize = zip.maxTotalInflatedSize.bytes,
            maxInMemorySize = zip.maxInMemorySize.bytes,
        )
    }
}
