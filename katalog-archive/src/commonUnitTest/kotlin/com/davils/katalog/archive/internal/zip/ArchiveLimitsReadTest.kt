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

package com.davils.katalog.archive.internal.zip

import com.davils.katalog.archive.UnsafeEntryReason
import com.davils.katalog.archive.ZipLimits
import com.davils.katalog.archive.fixture.TestLimits
import com.davils.katalog.archive.fixture.bytes
import com.davils.katalog.archive.fixture.entry
import com.davils.katalog.archive.fixture.open
import com.davils.katalog.archive.fixture.problemOf
import com.davils.katalog.archive.fixture.text
import com.davils.katalog.archive.fixture.zip
import com.davils.katalog.archive.internal.ArchiveLimit
import com.davils.katalog.archive.internal.ArchiveProblem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val CONTENT: String = "0123456789"
private const val AT_LIMIT: String = "may reach the limit"
private const val ENTRIES: Int = 3
private const val NAME_LENGTH: Int = 12
private const val SEGMENT_LENGTH: Int = 5
private const val RECORD_SIZE: Long = 47L
private const val RATIO: Int = 10
private const val PADDING: Int = 200_000

private fun exceeded(limit: ArchiveLimit, actual: Long, allowed: Long): ArchiveProblem =
    ArchiveProblem.LimitExceeded(limit = limit, actual = actual, allowed = allowed)

private fun entries(count: Int): ByteArray = zip { repeat(count) { index -> file(name = "$index", text = CONTENT) } }

private fun declaring(size: Long): ByteArray = zip {
    prefix = ByteString(ByteArray(PADDING))
    entry("big") {
        text = CONTENT
        deflated()
        hasDescriptor = true
        isZip64 = true
        this.size = size
    }
}

class ArchiveLimitsReadTest : FunSpec({
    context("the number of entries") {
        test(AT_LIMIT) {
            open(entries(ENTRIES)) { maxEntries = ENTRIES }.index.entries.size shouldBe ENTRIES
        }

        test("refuses one entry past the limit") {
            problemOf { open(entries(ENTRIES + 1)) { maxEntries = ENTRIES } } shouldBe
                exceeded(ArchiveLimit.Entries, actual = ENTRIES + 1L, allowed = ENTRIES.toLong())
        }
    }

    context("the size of the central directory") {
        test(AT_LIMIT) {
            open(entries(1)) { maxCentralDirectorySize = RECORD_SIZE }.index.entries.size shouldBe 1
        }

        test("refuses one byte past the limit") {
            problemOf { open(entries(1)) { maxCentralDirectorySize = RECORD_SIZE - 1L } } shouldBe
                exceeded(ArchiveLimit.CentralDirectorySize, actual = RECORD_SIZE, allowed = RECORD_SIZE - 1L)
        }
    }

    context("the length of a name and of a segment") {
        test("may reach the limits") {
            val archive = open(zip { file(name = "abcde/fghij/", text = CONTENT) }) {
                maxNameLength = NAME_LENGTH
                maxSegmentLength = SEGMENT_LENGTH
            }

            archive.index.skipped.shouldBeEmpty()
        }

        test("skips names one character past the limits") {
            val archive = open(
                zip {
                    file(name = "abcde/fghijk", text = CONTENT)
                    file(name = "abcdef", text = CONTENT)
                },
            ) {
                maxNameLength = NAME_LENGTH - 1
                maxSegmentLength = SEGMENT_LENGTH
            }

            archive.index.skipped.map { skipped -> skipped.reason } shouldBe
                listOf(UnsafeEntryReason.NameTooLong, UnsafeEntryReason.SegmentTooLong)
        }
    }

    context("the declared size of all entries") {
        test(AT_LIMIT) {
            open(declaring(CONTENT.length.toLong())) {
                maxTotalDeclaredSize = CONTENT.length.toLong()
            }.index.declaredSize shouldBe CONTENT.length.toLong()
        }

        test("refuses one byte past the limit, even for a size beyond any number") {
            val allowed = CONTENT.length.toLong()

            problemOf { open(declaring(allowed + 1L)) { maxTotalDeclaredSize = allowed } } shouldBe
                exceeded(ArchiveLimit.TotalDeclaredSize, actual = allowed + 1L, allowed = allowed)
            problemOf { open(declaring(Long.MAX_VALUE)) } shouldBe exceeded(
                ArchiveLimit.TotalDeclaredSize,
                actual = TestLimits.DEFAULT.maxTotalDeclaredSize + 1L,
                allowed = TestLimits.DEFAULT.maxTotalDeclaredSize,
            )
        }
    }

    context("the compression ratio") {
        test("is not checked up to the declared size of 1 MiB") {
            val archive = open(declaring(ZipLimits.MIN_RATIO_CHECKED_SIZE)) { maxCompressionRatio = 1 }

            archive.index.entries.size shouldBe 1
        }

        test(AT_LIMIT) {
            val archive = declaring(0L)
            val size = archive.size.toLong() * RATIO

            open(declaring(size)) { maxCompressionRatio = RATIO }.index.entries.size shouldBe 1
        }

        test("refuses a ratio past the limit") {
            val archive = declaring(0L)
            val size = archive.size.toLong() * (RATIO + 1)

            problemOf { open(declaring(size)) { maxCompressionRatio = RATIO } } shouldBe
                exceeded(ArchiveLimit.CompressionRatio, actual = RATIO + 1L, allowed = RATIO.toLong())
        }
    }

    context("the size of one read") {
        test(AT_LIMIT) {
            val archive = open(zip { file(name = "a", text = CONTENT) }) {
                maxEntrySize = CONTENT.length.toLong()
                maxInMemorySize = 1L
            }

            archive.text("a") shouldBe CONTENT
        }

        test("refuses an entry one byte past the limit before it is read") {
            val archive = open(zip { file(name = "a", text = CONTENT) }) {
                maxEntrySize = CONTENT.length - 1L
                maxInMemorySize = 1L
            }

            problemOf { archive.stream(archive.entry("a")) } shouldBe
                exceeded(ArchiveLimit.EntrySize, actual = CONTENT.length.toLong(), allowed = CONTENT.length - 1L)
        }
    }

    context("the bytes all reads of an archive produce") {
        test(AT_LIMIT) {
            val archive = open(zip { file(name = "a", text = CONTENT) }) {
                maxTotalInflatedSize = CONTENT.length * 2L
                maxEntrySize = CONTENT.length.toLong()
                maxInMemorySize = 1L
            }

            archive.text("a") shouldBe CONTENT
            archive.text("a") shouldBe CONTENT
        }

        test("stops the read that crosses the limit") {
            val archive = open(zip { file(name = "a", text = CONTENT) }) {
                maxTotalInflatedSize = CONTENT.length * 2L - 1L
                maxEntrySize = CONTENT.length.toLong()
                maxInMemorySize = 1L
            }

            archive.bytes(archive.entry("a"))
            problemOf { archive.bytes(archive.entry("a")) } shouldBe exceeded(
                ArchiveLimit.TotalInflatedSize,
                actual = CONTENT.length * 2L,
                allowed = CONTENT.length * 2L - 1L,
            )
        }
    }
})
