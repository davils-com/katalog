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

package com.davils.katalog.archive.fixture

import com.davils.katalog.archive.ZipLimits
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.core.limit.ArchiveLimits

internal class TestLimits {
    var maxEntries: Int = DEFAULT.maxEntries
    var maxCentralDirectorySize: Long = DEFAULT.maxCentralDirectorySize
    var maxNameLength: Int = DEFAULT.maxNameLength
    var maxSegmentLength: Int = DEFAULT.maxSegmentLength
    var maxTotalDeclaredSize: Long = DEFAULT.maxTotalDeclaredSize
    var maxCompressionRatio: Int = DEFAULT.maxCompressionRatio
    var maxEntrySize: Long = DEFAULT.maxEntrySize
    var maxTotalInflatedSize: Long = DEFAULT.maxTotalInflatedSize
    var maxInMemorySize: Long = DEFAULT.maxInMemorySize

    fun build(): ReadLimits = ReadLimits(
        maxEntries = maxEntries,
        maxCentralDirectorySize = maxCentralDirectorySize,
        maxNameLength = maxNameLength,
        maxSegmentLength = maxSegmentLength,
        maxTotalDeclaredSize = maxTotalDeclaredSize,
        maxCompressionRatio = maxCompressionRatio,
        maxEntrySize = maxEntrySize,
        maxTotalInflatedSize = maxTotalInflatedSize,
        maxInMemorySize = maxInMemorySize,
    )

    companion object {
        val DEFAULT: ReadLimits = ReadLimits.of(ZipLimits.DEFAULT, ArchiveLimits.DEFAULT)
    }
}
