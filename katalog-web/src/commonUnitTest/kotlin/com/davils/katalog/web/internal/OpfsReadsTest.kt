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

package com.davils.katalog.web.internal

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.web.internal.fixture.FakeFile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString

private const val SIZE: Int = 10
private const val CHUNK: Int = 4

private fun contentOf(size: Int): ByteArray = ByteArray(size) { index -> index.toByte() }

private suspend fun FakeFile.chunks(offset: Long = 0, length: Long? = null): List<ProviderResult<ByteString>> = flow {
    OpfsReads.emitRange(collector = this, file = this@chunks, offset = offset, length = length, chunkSize = CHUNK)
}.toList()

class OpfsReadsTest : FunSpec({
    context("a ranged read") {
        test("emits chunks of at most the asked size") {
            val file = FakeFile().apply { content = contentOf(SIZE) }

            file.chunks().map { chunk -> (chunk as ProviderResult.Success).value.size } shouldContainExactly
                listOf(CHUNK, CHUNK, 2)
        }

        test("ends with unavailable when the file changes between its chunks") {
            val file = FakeFile().apply {
                content = contentOf(SIZE)
                changeAtRead = 1
            }

            file.chunks().single() shouldBe ProviderResult.Failure(FileFailure.Unavailable(OpfsFailures.CHANGED))
        }

        test("reports a refused read and refused facts") {
            val unreadable = FakeFile().apply {
                content = contentOf(SIZE)
                readFailure = BrowserFailure.NotAllowed
            }
            val unstated = FakeFile().apply { factsFailure = BrowserFailure.NotFound }

            unreadable.chunks().single() shouldBe ProviderResult.Failure(FileFailure.Unavailable(OpfsFailures.DENIED))
            unstated.chunks().single() shouldBe ProviderResult.Failure(FileFailure.NotFound)
        }

        test("stops at a file that shrank") {
            val file = FakeFile().apply { content = contentOf(SIZE) }
            val shrunk = flow {
                OpfsReads.emitRange(collector = this, file = file, offset = 0, length = null, chunkSize = CHUNK)
            }
            file.content = contentOf(CHUNK)

            shrunk.toList().size shouldBe 1
        }

        test("clamps a negative offset and length") {
            val file = FakeFile().apply { content = contentOf(SIZE) }

            file.chunks(offset = -1, length = -1) shouldBe emptyList()
        }
    }
})
