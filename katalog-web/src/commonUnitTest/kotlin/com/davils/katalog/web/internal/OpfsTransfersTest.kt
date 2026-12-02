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

import com.davils.katalog.web.WebLimits
import com.davils.katalog.web.internal.fixture.FakeFile
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

private const val CHUNK: Int = WebLimits.MAX_TRANSFER_CHUNK
private const val TAIL: Int = 10
private const val SMALL: Long = 4

private fun bytesOf(size: Int): ByteArray = ByteArray(size) { index -> index.toByte() }

private suspend fun FakeFile.written(chunks: Flow<ByteArray>, maxBytes: Long = Long.MAX_VALUE): TransferOutcome =
    OpfsTransfers.write(file = this, chunks = chunks, maxBytes = maxBytes, keepExistingData = false)

class OpfsTransfersTest : FunSpec({
    context("a write") {
        test("splits large chunks, commits on close and counts the bytes") {
            val file = FakeFile()
            val content = bytesOf(CHUNK + TAIL)

            val total = (CHUNK + TAIL + TAIL).toLong()

            file.written(flowOf(content, bytesOf(TAIL))) shouldBe TransferOutcome(bytes = total, failure = null)
            file.writable.pieces shouldContainExactly listOf(CHUNK, TAIL, TAIL)
            file.writable.isClosed shouldBe true
            file.writable.isAborted shouldBe false
            file.content.size shouldBe CHUNK + TAIL + TAIL
        }

        test("keeps the existing data when asked") {
            val file = FakeFile().apply { content = bytesOf(TAIL) }

            OpfsTransfers.write(
                file = file,
                chunks = flowOf(bytesOf(TAIL)),
                maxBytes = CHUNK.toLong(),
                keepExistingData = true,
            )
            file.content.size shouldBe TAIL + TAIL
        }

        test("accepts the byte budget exactly and aborts beyond it, leaving the file untouched") {
            val exact = FakeFile()
            val beyond = FakeFile().apply { content = bytesOf(TAIL) }

            exact.written(flowOf(bytesOf(SMALL.toInt())), maxBytes = SMALL) shouldBe
                TransferOutcome(bytes = SMALL, failure = null)
            beyond.written(flowOf(bytesOf(SMALL.toInt()), bytesOf(1), bytesOf(1)), maxBytes = SMALL) shouldBe
                TransferOutcome(bytes = SMALL + 1, failure = BrowserFailure.TooLarge)
            beyond.writable.isAborted shouldBe true
            beyond.writable.isClosed shouldBe false
            beyond.content.size shouldBe TAIL
        }

        test("aborts when a write or the commit fails") {
            val unwritable = FakeFile().apply { writable.writeFailure = BrowserFailure.QuotaExceeded }
            val uncommittable = FakeFile().apply { writable.closeFailure = BrowserFailure.Aborted }

            unwritable.written(flowOf(bytesOf(TAIL))).failure shouldBe BrowserFailure.QuotaExceeded
            uncommittable.written(flowOf(bytesOf(TAIL))).failure shouldBe BrowserFailure.Aborted
            unwritable.writable.isAborted shouldBe true
            uncommittable.writable.isAborted shouldBe true
        }

        test("reports a file that cannot be opened") {
            val file = FakeFile().apply { openFailure = BrowserFailure.NoModificationAllowed }

            file.written(flowOf(bytesOf(TAIL))) shouldBe
                TransferOutcome(bytes = 0, failure = BrowserFailure.NoModificationAllowed)
        }

        test("aborts when the source fails or is cancelled") {
            val failing = FakeFile()
            val cancelled = FakeFile()

            shouldThrow<IllegalStateException> {
                failing.written(
                    flow {
                        emit(bytesOf(TAIL))
                        error("source failed")
                    },
                )
            }
            shouldThrow<CancellationException> {
                cancelled.written(flow { throw CancellationException("cancelled") })
            }
            failing.writable.isAborted shouldBe true
            cancelled.writable.isAborted shouldBe true
        }
    }

    context("a read") {
        test("takes a whole file in chunks") {
            val file = FakeFile().apply { content = bytesOf(CHUNK + TAIL) }

            OpfsTransfers.readAll(file = file, maxBytes = CHUNK + TAIL).valueOrNull() shouldBe file.content
            file.reads shouldContainExactly listOf(CHUNK, TAIL)
        }

        test("refuses a file beyond the limit before reading it") {
            val file = FakeFile().apply { content = bytesOf(TAIL + 1) }

            OpfsTransfers.readAll(file = file, maxBytes = TAIL) shouldBe BrowserResult.Failed(BrowserFailure.TooLarge)
            file.reads shouldBe emptyList()
        }

        test("reports what the browser refuses") {
            val unstated = FakeFile().apply { factsFailure = BrowserFailure.NotFound }
            val unreadable = FakeFile().apply {
                content = bytesOf(TAIL)
                readFailure = BrowserFailure.NotAllowed
            }

            OpfsTransfers.readAll(
                file = unstated,
                maxBytes = TAIL,
            ) shouldBe BrowserResult.Failed(BrowserFailure.NotFound)
            OpfsTransfers.readAll(file = unreadable, maxBytes = TAIL) shouldBe
                BrowserResult.Failed(BrowserFailure.NotAllowed)
        }

        test("reads a range and stops at the end of the file") {
            val file = FakeFile().apply { content = bytesOf(TAIL) }

            OpfsTransfers.readRange(file = file, offset = 2, length = TAIL).valueOrNull()?.size shouldBe TAIL - 2
        }

        test("notices a file that changed between its chunks") {
            val file = FakeFile().apply {
                content = bytesOf(CHUNK + TAIL)
                changeAtRead = 2
            }

            OpfsTransfers.readRange(file = file, offset = 0, length = CHUNK + TAIL) shouldBe
                BrowserResult.Failed(BrowserFailure.Changed)
        }

        test("refuses a chunk longer than asked for") {
            val file = FakeFile().apply {
                content = bytesOf(TAIL)
                overlongBy = 1
            }

            OpfsTransfers.readRange(file = file, offset = 0, length = 2) shouldBe
                BrowserResult.Failed(BrowserFailure.Failed)
        }

        test("of nothing reads nothing") {
            val file = FakeFile()

            OpfsTransfers.readAll(file = file, maxBytes = TAIL).valueOrNull()?.size shouldBe 0
            file.reads shouldBe emptyList()
        }
    }
})
