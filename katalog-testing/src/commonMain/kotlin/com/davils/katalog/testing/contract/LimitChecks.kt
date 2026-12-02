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
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.WritableProvider
import com.davils.katalog.testing.ContractViolation
import com.davils.katalog.testing.ProviderCheck
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val GROUP: String = "limits"
private const val WRITING: String = "the write"
private const val UNCHANGED: String = "the content left as it was"
private const val SIZE: Long = 5L
private const val MANY_CHUNKS: Int = 1_000
private val EXACT: ByteString = "12345".encodeToByteString()
private val OVER: ByteString = "123456".encodeToByteString()
private val NEW: RelativePath = RelativePath.parse("limited.txt")

internal class LimitChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "writes a file of exactly the largest size") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(
                    provider.write(path = NEW, chunks = flowOf(EXACT), mode = WriteMode.Replace, maxSize = SIZE),
                    WRITING,
                )
                Expect.equal(actual = subject.bytesOf(provider, NEW), expected = EXACT, what = "the content")
            }
        },
        ProviderCheck(group = GROUP, name = "refuses a write one byte past the largest size and keeps the file") {
            subject.useAs<WritableProvider> { provider ->
                val failure = Expect.failureOf(
                    provider.write(path = Seed.A, chunks = flowOf(OVER), mode = WriteMode.Replace, maxSize = SIZE),
                    WRITING,
                )
                Expect.isTrue(isFileSize(failure), "a write past the size should fail with the limit, not $failure")
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = Seed.HELLO_BYTES, what = UNCHANGED)
            }
        },
        ProviderCheck(group = GROUP, name = "counts the kept content of an append against the largest size") {
            subject.useAs<WritableProvider> { provider ->
                val appended = provider.write(
                    path = Seed.A,
                    chunks = flowOf(EXACT),
                    mode = WriteMode.Append,
                    maxSize = SIZE,
                )
                Expect.isTrue(isFileSize(Expect.failureOf(appended, WRITING)), "an append past the size should fail")
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = Seed.HELLO_BYTES, what = UNCHANGED)
            }
        },
        ProviderCheck(group = GROUP, name = "stops collecting an endless write at the largest size") {
            subject.useAs<WritableProvider> { provider ->
                var collected = 0
                val endless = flow {
                    while (true) {
                        collected++
                        if (collected > MANY_CHUNKS) throw ContractViolation("the provider collected past its limit")
                        emit(EXACT)
                    }
                }
                val failure = Expect.failureOf(
                    provider.write(path = NEW, chunks = endless, mode = WriteMode.Replace, maxSize = SIZE),
                    WRITING,
                )
                Expect.isTrue(isFileSize(failure), "an endless write should fail with the limit, not $failure")
                Expect.failure(provider.attributes(NEW), FileFailure.NotFound, "the refused file")
            }
        },
    )

    private fun isFileSize(failure: FileFailure): Boolean =
        (failure as? FileFailure.LimitExceeded)?.limit == FileLimit.FileSize
}
