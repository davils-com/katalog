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

package com.davils.katalog.core.provider

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.RelativePath
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlin.time.Instant

private val HIDDEN: RelativePath = RelativePath.parse("a‮b")
private val ATTRIBUTES: FileAttributes = FileAttributes(FileKind.File, 0L, Instant.fromEpochMilliseconds(0L))

class ProviderValuesTest : FunSpec({
    context("results") {
        test("map, chain and tell their failure") {
            val success: ProviderResult<Int> = ProviderResult.Success(1)
            val failure: ProviderResult<Int> = ProviderResult.Failure(FileFailure.NotFound)
            success.map { value -> value + 1 }.getOrNull() shouldBe 2
            failure.map { value -> value + 1 } shouldBe failure
            success.flatMap { value -> ProviderResult.Success(value * 2) }.getOrNull() shouldBe 2
            failure.flatMap { value -> ProviderResult.Success(value) } shouldBe failure
            success.failureOrNull() shouldBe null
            failure.failureOrNull() shouldBe FileFailure.NotFound
            failure.getOrNull() shouldBe null
            success.toString() shouldBe "Success(Int)"
            ProviderResult.Success(null).toString() shouldBe "Success()"
            failure.toString() shouldBe "Failure(NotFound)"
            success.hashCode() shouldBe ProviderResult.Success(1).hashCode()
            failure.hashCode() shouldBe ProviderResult.Failure(FileFailure.NotFound).hashCode()
        }
    }

    context("hints and entries") {
        test("are values that show their paths escaped") {
            val hints = listOf(
                ProviderHint.Touched(HIDDEN),
                ProviderHint.Resync(HIDDEN, isRecursive = true),
                ProviderHint.Moved(HIDDEN, HIDDEN),
            )
            hints.forEach { hint ->
                hint.toString() shouldNotContain "‮"
                hint shouldBe hint
                hint.hashCode() shouldBe hint.hashCode()
            }
            val entry = DirectoryEntry("a‮b", ATTRIBUTES)
            entry.toString() shouldNotContain "‮"
            entry shouldBe DirectoryEntry("a‮b", ATTRIBUTES)
            entry.hashCode() shouldBe DirectoryEntry("a‮b", ATTRIBUTES).hashCode()
        }
    }

    context("reserved names") {
        test("reserve the prefix and name staged writes") {
            ReservedNames.isReserved(".katalog-x") shouldBe true
            ReservedNames.isReserved("katalog-x") shouldBe false
            ReservedNames.staging("t") shouldBe ".katalog-staging.t.part"
            ReservedNames.isStaging(ReservedNames.staging("t")) shouldBe true
            ReservedNames.isStaging(".katalog-staging.t") shouldBe false
            ReservedNames.isStaging("x.part") shouldBe false
        }
    }

    context("capabilities") {
        test("are read from the interfaces a provider implements") {
            ProviderCapability.of(memoryProvider()) shouldBe ProviderCapability.entries.toSet()
            ProviderCapability.of(object : FileProvider by memoryProvider() {}) shouldBe emptySet()
        }
    }
})
