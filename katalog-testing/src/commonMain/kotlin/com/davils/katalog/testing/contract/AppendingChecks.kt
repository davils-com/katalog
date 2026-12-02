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
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.AppendableProvider
import com.davils.katalog.testing.ProviderCheck
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val GROUP: String = "appending"
private const val OPENING: String = "opening for appending"
private const val APPENDING: String = "the append"
private const val FLUSHING: String = "the flush"
private const val CLOSING: String = "closing the channel"
private const val CONTENT: String = "the content"
private val LOG: RelativePath = RelativePath.parse("logs/deep/app.log")

internal class AppendingChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = growing() + closing()

    private fun growing(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "appends only the new bytes to an existing file") {
            subject.useAs<AppendableProvider> { provider ->
                val channel = Expect.success(provider.openAppend(Seed.A), OPENING)
                Expect.equal(actual = channel.size, expected = Seed.HELLO_BYTES.size.toLong(), what = "the opened size")
                Expect.success(channel.append(" world".encodeToByteString()), APPENDING)
                Expect.success(channel.flush(), FLUSHING)
                Expect.equal(actual = channel.size, expected = HELLO_WORLD.size.toLong(), what = "the grown size")
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = HELLO_WORLD, what = CONTENT)
                Expect.success(channel.close(), CLOSING)
            }
        },
        ProviderCheck(group = GROUP, name = "creates a missing file and the directories above it") {
            subject.useAs<AppendableProvider> { provider ->
                val channel = Expect.success(provider.openAppend(LOG), OPENING)
                Expect.equal(actual = channel.size, expected = 0L, what = "the size of a new file")
                Expect.success(channel.append(Seed.HELLO_BYTES), APPENDING)
                Expect.success(channel.close(), CLOSING)
                Expect.equal(actual = subject.bytesOf(provider, LOG), expected = Seed.HELLO_BYTES, what = CONTENT)
            }
        },
        ProviderCheck(group = GROUP, name = "keeps the appends of two channels whole and each in its order") {
            subject.useAs<AppendableProvider> { provider ->
                val first = Expect.success(provider.openAppend(LOG), OPENING)
                val second = Expect.success(provider.openAppend(LOG), OPENING)
                Expect.success(first.append(FIRST), APPENDING)
                Expect.success(second.append(SECOND), APPENDING)
                Expect.success(first.append(THIRD), APPENDING)
                Expect.success(first.close(), CLOSING)
                Expect.success(second.close(), CLOSING)
                val content = subject.bytesOf(provider, LOG)
                Expect.isTrue(content in INTERLEAVINGS, "the appends of two channels stay whole and in order")
            }
        },
        ProviderCheck(group = GROUP, name = "refuses a directory and the root") {
            subject.useAs<AppendableProvider> { provider ->
                val wrongKind = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
                Expect.failure(provider.openAppend(Seed.ONE), wrongKind, OPENING)
                Expect.failureOf(provider.openAppend(RelativePath.EMPTY), "opening the root")
            }
        },
    )

    private fun closing(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "closes twice and answers unavailable afterwards") {
            subject.useAs<AppendableProvider> { provider ->
                val channel = Expect.success(provider.openAppend(LOG), OPENING)
                Expect.success(channel.close(), CLOSING)
                Expect.success(channel.close(), "closing the channel again")
                Expect.isTrue(channel.isClosed, "a closed channel tells so")
                val appended = Expect.failureOf(channel.append(ONE), "an append after close")
                val flushed = Expect.failureOf(channel.flush(), "a flush after close")
                Expect.isTrue(
                    appended is FileFailure.Unavailable && flushed is FileFailure.Unavailable,
                    "closed means unavailable",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "answers unavailable once the provider was closed") {
            subject.useAs<AppendableProvider> { provider ->
                val channel = Expect.success(provider.openAppend(LOG), OPENING)
                provider.close()
                val appended = Expect.failureOf(channel.append(ONE), "an append after the provider was closed")
                Expect.isTrue(appended is FileFailure.Unavailable, "a closed provider means unavailable")
                channel.close()
            }
        },
    )

    private companion object {
        val ONE: ByteString = "1".encodeToByteString()
        val FIRST: ByteString = "aa".encodeToByteString()
        val SECOND: ByteString = "bb".encodeToByteString()
        val THIRD: ByteString = "cc".encodeToByteString()
        val INTERLEAVINGS: Set<ByteString> =
            setOf("aabbcc", "aaccbb", "bbaacc").mapTo(mutableSetOf()) { text -> text.encodeToByteString() }
        val HELLO_WORLD: ByteString = "hello world".encodeToByteString()
    }
}
