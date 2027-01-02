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
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.WatchableProvider
import com.davils.katalog.core.provider.WritableProvider
import com.davils.katalog.testing.ContractViolation
import com.davils.katalog.testing.ProviderCheck
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.seconds

private const val GROUP: String = "watching"
private const val WATCHING: String = "the watch"
private const val LIMIT: Long = 1L shl 20
private val TIMEOUT = 5.seconds
private val NEW: RelativePath = RelativePath.parse("watched.txt")
private val BYTES = "watched".encodeToByteString()

internal class WatchingChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "hints at a write it performed itself") {
            subject.useAs<WatchableProvider> { provider ->
                val writer = writable(provider)
                val isHinted = isHintedWhile(provider, NEW) {
                    writer.write(path = NEW, chunks = flowOf(BYTES), mode = WriteMode.Replace, maxSize = LIMIT)
                }
                Expect.isTrue(isHinted, "a hint should touch the written file")
            }
        },
        ProviderCheck(group = GROUP, name = "hints at a deletion") {
            subject.useAs<WatchableProvider> { provider ->
                val isHinted = isHintedWhile(provider, Seed.A) { writable(provider).delete(Seed.A) }
                Expect.isTrue(isHinted, "a hint should touch the deleted file")
            }
        },
        ProviderCheck(group = GROUP, name = "refuses to watch after it was closed") {
            subject.useAs<WatchableProvider> { provider ->
                provider.close()
                val failure = Expect.failureOf(provider.watch(), WATCHING)
                Expect.isTrue(failure is FileFailure.Unavailable, "a closed provider should answer unavailable")
            }
        },
    )

    private fun writable(provider: WatchableProvider): WritableProvider =
        provider as? WritableProvider ?: throw ContractViolation("A watched provider of the contract must write")

    private suspend fun isHintedWhile(
        provider: WatchableProvider,
        path: RelativePath,
        action: suspend () -> Unit,
    ): Boolean = coroutineScope {
        val hints = Expect.success(provider.watch(), WATCHING)
        val found = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(TIMEOUT) { hints.firstOrNull { hint -> touches(hint, path) } }
        }
        yield()
        action()
        found.await() != null
    }

    private fun touches(hint: ProviderHint, path: RelativePath): Boolean = when (hint) {
        is ProviderHint.Touched -> hint.path == path || hint.path == path.parent
        is ProviderHint.Resync -> path.startsWith(hint.path)
        is ProviderHint.Moved -> hint.from == path || hint.to == path
    }
}
