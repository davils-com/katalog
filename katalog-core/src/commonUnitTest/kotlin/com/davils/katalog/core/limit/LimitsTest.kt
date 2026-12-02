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

import com.davils.katalog.core.FileSystemViolationCodes
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe

private fun limitCodes(block: FileLimitsBuilder.() -> Unit): List<String> {
    val builder = FileLimitsBuilder()
    builder.block()
    return builder.validate().violations.map { violation -> violation.code.value }
}

private const val VIOLATIONS: Int = 10

class LimitsTest : FunSpec({
    context("file limits") {
        test("accept every limit at its ceiling") {
            limitCodes {
                maxFileSize = FileSystemLimits.HARD_MAX_FILE_SIZE
                maxEntries = FileSystemLimits.HARD_MAX_ENTRIES
                maxDepth = FileSystemLimits.MAX_DEPTH
                maxPathLength = FileSystemLimits.MAX_PATH_LENGTH
                maxOperationEntries = FileSystemLimits.HARD_MAX_OPERATION_ENTRIES
                maxOperationBytes = FileSystemLimits.HARD_MAX_OPERATION_BYTES
                archive {
                    maxEntries = FileSystemLimits.HARD_ARCHIVE_ENTRIES
                    maxUncompressedBytes = FileSystemLimits.HARD_ARCHIVE_BYTES
                    maxCompressionRatio = FileSystemLimits.HARD_COMPRESSION_RATIO
                    maxNesting = FileSystemLimits.HARD_ARCHIVE_NESTING
                }
            } shouldBe emptyList()
        }

        test("refuse every limit past its ceiling and below one") {
            val codes = limitCodes {
                maxFileSize = FileSystemLimits.HARD_MAX_FILE_SIZE + 1
                maxEntries = 0
                maxDepth = FileSystemLimits.MAX_DEPTH + 1
                maxPathLength = FileSystemLimits.MAX_PATH_LENGTH + 1
                maxOperationEntries = FileSystemLimits.HARD_MAX_OPERATION_ENTRIES + 1
                maxOperationBytes = FileSystemLimits.HARD_MAX_OPERATION_BYTES + 1
                archive {
                    maxEntries = FileSystemLimits.HARD_ARCHIVE_ENTRIES + 1
                    maxUncompressedBytes = 0L
                    maxCompressionRatio = FileSystemLimits.HARD_COMPRESSION_RATIO + 1
                    maxNesting = FileSystemLimits.HARD_ARCHIVE_NESTING + 1
                }
            }
            codes.size shouldBe VIOLATIONS
            codes shouldContain FileSystemViolationCodes.INVALID_LIMIT.value
        }

        test("are values") {
            FileLimits.DEFAULT shouldBe FileLimitsBuilder().build()
            val files = FileLimitsBuilder().build()
            FileLimits.DEFAULT.hashCode() shouldBe files.hashCode()
            ArchiveLimits.DEFAULT shouldBe ArchiveLimitsBuilder().build()
            val archives = ArchiveLimitsBuilder().build()
            ArchiveLimits.DEFAULT.hashCode() shouldBe archives.hashCode()
            FileLimits.DEFAULT.maxFileSize shouldBe FileLimitsBuilder.DEFAULT_MAX_FILE_SIZE
            FileLimits.DEFAULT.toString() shouldBe "FileLimits(maxFileSize=67108864, maxEntries=100000, maxDepth=64, " +
                "maxPathLength=4096, maxOperationEntries=1000000, maxOperationBytes=4294967296, archive=" +
                "ArchiveLimits(maxEntries=100000, maxUncompressedBytes=1073741824, maxCompressionRatio=100, " +
                "maxNesting=3), maxLineLength=65536)"
        }
    }
})
