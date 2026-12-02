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
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderCapability
import com.davils.katalog.testing.ProviderCheck
import kotlinx.coroutines.flow.toList

private const val GROUP: String = "declaration"

internal class DeclarationChecks(
    private val subject: ContractSubject,
    private val capabilities: Set<ProviderCapability>,
) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "implements exactly the declared capabilities") {
            subject.use { provider ->
                Expect.equal(
                    actual = ProviderCapability.of(provider),
                    expected = capabilities,
                    what = "the capabilities",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "closes twice without harm") {
            subject.use { provider ->
                provider.close()
                provider.close()
            }
        },
        ProviderCheck(group = GROUP, name = "answers unavailable to every call after it was closed") {
            subject.use { provider ->
                provider.close()
                val listed = Expect.failureOf(provider.list(RelativePath.EMPTY), "a listing after close")
                val read = Expect.failureOf(provider.attributes(Seed.A), "the attributes after close")
                val reading = provider.read(path = Seed.A, offset = 0L, length = null, chunkSize = subject.chunkSize)
                val chunks = reading.toList()
                val streamed = Expect.failureOf(chunks.single(), "a read after close")
                val failures = listOf(listed, read, streamed)
                Expect.isTrue(
                    failures.all { failure -> failure is FileFailure.Unavailable },
                    "closed means unavailable",
                )
            }
        },
    )
}
