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
import com.davils.kore.core.size.mebibytes
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val LENGTH: Int = 10
private const val DEFAULT_NAME_LENGTH: Int = 4_096

private fun codesOf(block: ZipLimitsBuilder.() -> Unit): List<ViolationCode> =
    shouldThrow<ValidationException> { zipLimits(block) }.report.violations.map { violation -> violation.code }

private fun ceilings(): List<ZipLimitsBuilder.() -> Unit> = listOf(
    { maxCentralDirectorySize = ZipLimits.HARD_MAX_CENTRAL_DIRECTORY_SIZE },
    { maxNameLength = ZipLimits.HARD_MAX_NAME_LENGTH },
    { maxSegmentLength = ZipLimits.HARD_MAX_SEGMENT_LENGTH },
    {
        maxEntrySize = ZipLimits.HARD_MAX_ENTRY_SIZE
        maxTotalInflatedSize = ZipLimits.HARD_MAX_TOTAL_INFLATED_SIZE
    },
    { maxInMemorySize = ZipLimits.HARD_MAX_IN_MEMORY_SIZE },
    { maxManifestLength = ZipLimits.HARD_MAX_MANIFEST_LENGTH },
    { maxManifestSections = ZipLimits.HARD_MAX_MANIFEST_SECTIONS },
    { maxManifestAttributes = ZipLimits.HARD_MAX_MANIFEST_ATTRIBUTES },
)

private fun pastCeilings(): List<ZipLimitsBuilder.() -> Unit> = listOf(
    { maxCentralDirectorySize = DataSize(ZipLimits.HARD_MAX_CENTRAL_DIRECTORY_SIZE.bytes + 1L) },
    { maxNameLength = ZipLimits.HARD_MAX_NAME_LENGTH + 1 },
    { maxSegmentLength = ZipLimits.HARD_MAX_SEGMENT_LENGTH + 1 },
    {
        maxEntrySize = DataSize(ZipLimits.HARD_MAX_ENTRY_SIZE.bytes + 1L)
        maxTotalInflatedSize = ZipLimits.HARD_MAX_TOTAL_INFLATED_SIZE
    },
    { maxTotalInflatedSize = DataSize(ZipLimits.HARD_MAX_TOTAL_INFLATED_SIZE.bytes + 1L) },
    { maxInMemorySize = DataSize(ZipLimits.HARD_MAX_IN_MEMORY_SIZE.bytes + 1L) },
    { maxManifestLength = ZipLimits.HARD_MAX_MANIFEST_LENGTH + 1 },
    { maxManifestSections = ZipLimits.HARD_MAX_MANIFEST_SECTIONS + 1 },
    { maxManifestAttributes = ZipLimits.HARD_MAX_MANIFEST_ATTRIBUTES + 1 },
)

class ZipLimitsTest : FunSpec({
    context("the defaults") {
        test("are valid and documented") {
            val limits = ZipLimits.DEFAULT

            limits.maxNameLength shouldBe DEFAULT_NAME_LENGTH
            limits.maxSegmentLength shouldBe ZipLimits.HARD_MAX_SEGMENT_LENGTH
            limits.maxInMemorySize shouldBe 16.mebibytes
            limits shouldBe zipLimits { }
            limits.hashCode() shouldBe zipLimits { }.hashCode()
            limits shouldNotBe zipLimits { maxManifestSections = LENGTH }
            limits.equals(LENGTH) shouldBe false
            limits.toString() shouldContain "maxNameLength=4096"
        }
    }

    context("a hard ceiling") {
        test("may be reached by every limit") {
            ceilings().forEach { block -> zipLimits(block) }
        }

        test("refuses every limit one past it") {
            pastCeilings().forEach { block ->
                codesOf(block) shouldContainExactly listOf(ArchiveViolationCodes.ABOVE_CEILING)
            }
        }
    }

    context("a limit") {
        test("must be positive") {
            codesOf { maxNameLength = 0 } shouldContainExactly
                listOf(ArchiveViolationCodes.NOT_POSITIVE, ArchiveViolationCodes.INCONSISTENT_LIMITS)
            codesOf { maxManifestSections = -1 } shouldContainExactly listOf(ArchiveViolationCodes.NOT_POSITIVE)
        }

        test("must agree with the others") {
            codesOf {
                maxNameLength = LENGTH
                maxSegmentLength = LENGTH + 1
            } shouldContainExactly listOf(ArchiveViolationCodes.INCONSISTENT_LIMITS)
            codesOf { maxEntrySize = 1.mebibytes } shouldContainExactly
                listOf(ArchiveViolationCodes.INCONSISTENT_LIMITS)
            codesOf { maxTotalInflatedSize = 1.mebibytes } shouldContainExactly
                listOf(ArchiveViolationCodes.INCONSISTENT_LIMITS)
        }

        test("may be lowered") {
            zipLimits { maxManifestSections = 1 }.maxManifestSections shouldBe 1
        }
    }

    context("an opener") {
        test("compares by its limits") {
            zipOpener() shouldBe zipOpener(ZipLimits.DEFAULT)
            zipOpener().hashCode() shouldBe zipOpener().hashCode()
            zipOpener() shouldNotBe zipOpener(zipLimits { maxManifestSections = LENGTH })
            zipOpener().equals(LENGTH) shouldBe false
            zipOpener().toString() shouldContain "ZipLimits"
        }
    }
})
