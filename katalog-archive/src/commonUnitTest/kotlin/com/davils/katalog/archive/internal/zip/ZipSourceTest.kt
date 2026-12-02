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

import com.davils.katalog.archive.fixture.corruption
import com.davils.katalog.archive.fixture.problemOf
import com.davils.katalog.archive.fixture.sourceOf
import com.davils.katalog.archive.internal.Defect
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val SIZE: Int = 10
private const val START: Long = 2L

private fun source(): ZipSource = ZipSource(
    size = SIZE.toLong(),
    reader = sourceOf(ByteArray(SIZE) { index -> index.toByte() }),
)

class ZipSourceTest : FunSpec({
    context("reads") {
        test("stay inside the source") {
            problemOf { source().bytes(offset = -1L, length = 1) } shouldBe corruption(Defect.EntryOutOfBounds)
            problemOf { source().bytes(offset = SIZE.toLong(), length = 1) } shouldBe
                corruption(Defect.EntryOutOfBounds)
        }

        test("hand out the bytes of their range") {
            source().bytes(offset = START, length = 1) shouldBe byteArrayOf(START.toByte())
        }
    }

    context("a source") {
        test("cannot have a negative size") {
            shouldThrow<IllegalArgumentException> { ZipSource(size = -1L, reader = sourceOf(ByteArray(0))) }
        }
    }
})
