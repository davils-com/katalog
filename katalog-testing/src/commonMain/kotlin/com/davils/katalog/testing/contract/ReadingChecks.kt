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

package com.davils.katalog.testing.contract

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.testing.ProviderCheck
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch

private const val GROUP: String = "reading"
private val CHUNK_SIZES: Set<Int> = setOf(1, 2)
private const val RANGE_END: Int = 4
private const val RANGE_LENGTH: Long = 3L
private const val FIRST: String = "the first element"

internal class ReadingChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = contentChecks() + boundaryChecks()

    private fun contentChecks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "reads back what was seeded") {
            subject.use { provider ->
                val content = subject.bytesOf(provider, Seed.A)
                Expect.equal(actual = content, expected = Seed.HELLO_BYTES, what = "the content")
            }
        },
        ProviderCheck(group = GROUP, name = "reads in chunks of at most the asked size") {
            subject.use { provider ->
                val chunks = provider.read(path = Seed.A, offset = 0L, length = null, chunkSize = 2)
                val sizes = chunksOfFlow(chunks).map { chunk -> chunk.size }
                val unexpected = sizes.toSet() - CHUNK_SIZES
                Expect.equal(
                    actual = unexpected,
                    expected = emptySet(),
                    what = "the chunk sizes other than one or two bytes",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "reads a range and no more") {
            subject.use { provider ->
                val chunks = subject.chunksOf(provider = provider, path = Seed.A, offset = 1L, length = RANGE_LENGTH)
                Expect.equal(
                    actual = chunks.joined(),
                    expected = Seed.HELLO_BYTES.substring(startIndex = 1, endIndex = RANGE_END),
                    what = "the range",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "clamps a range at the end of the file") {
            subject.use { provider ->
                val chunks = subject.chunksOf(
                    provider = provider,
                    path = Seed.A,
                    offset = RANGE_END.toLong(),
                    length = Long.MAX_VALUE,
                )
                Expect.equal(
                    actual = chunks.joined(),
                    expected = Seed.HELLO_BYTES.substring(RANGE_END),
                    what = "the clamped range",
                )
            }
        },
    )

    private fun boundaryChecks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "reads nothing past the end of the file") {
            subject.use { provider ->
                val chunks = subject.chunksOf(
                    provider = provider,
                    path = Seed.A,
                    offset = Long.MAX_VALUE,
                    length = null,
                )
                Expect.equal(actual = chunks, expected = emptyList(), what = "the chunks past the end")
            }
        },
        ProviderCheck(group = GROUP, name = "fails with not found for a missing file") {
            subject.use { provider ->
                Expect.equal(
                    actual = subject.firstResult(provider, Seed.MISSING),
                    expected = ProviderResult.Failure(FileFailure.NotFound),
                    what = FIRST,
                )
            }
        },
        ProviderCheck(group = GROUP, name = "fails with the wrong kind for a directory") {
            subject.use { provider ->
                val wrongKind = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
                val expected = ProviderResult.Failure(wrongKind)
                Expect.equal(subject.firstResult(provider, Seed.ONE), expected, FIRST)
            }
        },
        ProviderCheck(group = GROUP, name = "lets a cancellation pass through a read") {
            subject.use { provider ->
                val chunks = provider.read(path = Seed.A, offset = 0L, length = null, chunkSize = 1)
                val isCancelled = coroutineScope {
                    val job = launch { chunks.collect { currentCoroutineContext().cancel() } }
                    job.join()
                    job.isCancelled
                }
                Expect.isTrue(isCancelled, "the read was cancelled")
            }
        },
    )
}
