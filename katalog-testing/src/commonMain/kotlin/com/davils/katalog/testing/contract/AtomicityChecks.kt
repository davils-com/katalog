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
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.WritableProvider
import com.davils.katalog.testing.ProviderCheck
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.encodeToByteString

private const val GROUP: String = "atomicity"
private const val UNCHANGED: String = "the content left as it was"
private const val BROKEN: String = "the chunks broke off"
private val PART = "par".encodeToByteString()
private val NEW: RelativePath = RelativePath.parse("half.txt")
private const val LIMIT: Long = 1L shl 20

internal class AtomicityChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "keeps the old content when the chunks of a write break off") {
            subject.useAs<WritableProvider> { provider ->
                val broken = flow {
                    emit(PART)
                    error(BROKEN)
                }
                attempted { provider.write(path = Seed.A, chunks = broken, mode = WriteMode.Replace, maxSize = LIMIT) }
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = Seed.HELLO_BYTES, what = UNCHANGED)
            }
        },
        ProviderCheck(group = GROUP, name = "creates no file when the chunks of a new file break off") {
            subject.useAs<WritableProvider> { provider ->
                val broken = flow {
                    emit(PART)
                    error(BROKEN)
                }
                attempted { provider.write(path = NEW, chunks = broken, mode = WriteMode.CreateNew, maxSize = LIMIT) }
                Expect.failure(provider.attributes(NEW), FileFailure.NotFound, "the broken file")
            }
        },
        ProviderCheck(group = GROUP, name = "keeps the old content when a write is cancelled") {
            subject.useAs<WritableProvider> { provider ->
                val started = CompletableDeferred<Unit>()
                val stalled = flow {
                    emit(PART)
                    started.complete(Unit)
                    awaitCancellation()
                }
                coroutineScope {
                    val writing = launch(start = CoroutineStart.UNDISPATCHED) {
                        provider.write(path = Seed.A, chunks = stalled, mode = WriteMode.Replace, maxSize = LIMIT)
                    }
                    started.await()
                    writing.cancelAndJoin()
                }
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = Seed.HELLO_BYTES, what = UNCHANGED)
            }
        },
    )
}
