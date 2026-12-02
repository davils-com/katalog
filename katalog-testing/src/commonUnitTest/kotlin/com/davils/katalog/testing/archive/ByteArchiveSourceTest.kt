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

package com.davils.katalog.testing.archive

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.ProviderResult
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.encodeToByteString

private const val CONTENT: String = "0123456789"
private const val CHUNK: Int = 4
private const val START: Long = 3L
private const val LENGTH: Long = 6L

class ByteArchiveSourceTest : FunSpec({
    context("a read") {
        test("hands out its range in chunks and clamps it at the end") {
            val source = ByteArchiveSource(CONTENT.encodeToByteString(), chunkSize = CHUNK)

            source.read(offset = START, length = LENGTH).toList() shouldBe listOf(
                ProviderResult.Success("3456".encodeToByteString()),
                ProviderResult.Success("78".encodeToByteString()),
            )
            source.read(offset = START, length = Long.MAX_VALUE).toList().size shouldBe 2
            source.read(offset = Long.MAX_VALUE, length = 1L).toList() shouldBe emptyList()
            source.attributes.size shouldBe CONTENT.length.toLong()
            source.toString() shouldBe "ByteArchiveSource(size=10)"
        }

        test("fails with the failure of the source") {
            val failure = FileFailure.Unavailable("gone")
            val source = ByteArchiveSource(CONTENT.encodeToByteString(), failure = failure)

            source.read(offset = 0L, length = LENGTH).toList() shouldBe listOf(ProviderResult.Failure(failure))
        }
    }

    context("a source") {
        test("needs a positive chunk size") {
            shouldThrow<IllegalArgumentException> { ByteArchiveSource(CONTENT.encodeToByteString(), chunkSize = 0) }
        }
    }
})
