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
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.web.internal.fixture.FakeFile
import com.davils.katalog.web.internal.fixture.FakeLocks
import com.davils.katalog.web.internal.fixture.MemoryOpfs
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.io.bytestring.encodeToByteString

private const val LOCK: String = "katalog.opfs:append:"
private const val KEPT: String = "ab"
private val DONE: ProviderResult<Unit> = ProviderResult.Success(Unit)

private const val GROWN: Long = 4L

private fun opened(
    file: FakeFile = FakeFile().apply { content = KEPT.encodeToByteArray() },
    locks: FakeLocks = FakeLocks(),
    lockName: String? = LOCK,
    isOpen: () -> Boolean = { true },
): OpfsAppendChannel {
    val commits = OpfsCommits(tree = OpfsTree(MemoryOpfs(), RelativePath.EMPTY), locks = locks, lockName = lockName)
    return OpfsAppendChannel(file = file, commits = commits, opened = KEPT.length.toLong(), isOpen = isOpen)
}

private fun FakeFile.text(): String = content.decodeToString()

private fun file(): FakeFile = FakeFile().apply { content = KEPT.encodeToByteArray() }

class OpfsAppendChannelTest : FunSpec({
    context("an append channel of the origin private file system") {
        test("keeps appends until a flush commits them at the end of the file") {
            val file = file()
            val locks = FakeLocks()
            val channel = opened(file = file, locks = locks)
            channel.append("cd".encodeToByteString()) shouldBe DONE
            file.text() shouldBe KEPT
            channel.size shouldBe GROWN
            channel.flush() shouldBe DONE
            file.text() shouldBe "abcd"
            locks.releases shouldBe 1
            channel.flush() shouldBe DONE
            locks.requests.size shouldBe 1
            channel.toString() shouldContain "OpfsAppendChannel(size=4"
        }

        test("keeps what a failed flush did not commit") {
            val file = file()
            val channel = opened(file = file)
            file.writable.writeFailure = BrowserFailure.QuotaExceeded
            channel.append("cd".encodeToByteString())
            val failed = channel.flush() as ProviderResult.Failure
            (failed.failure as FileFailure.LimitExceeded).limit shouldBe FileLimit.StorageSpace
            file.writable.writeFailure = BrowserFailure.Failed
            val broken = channel.flush() as ProviderResult.Failure
            broken.failure shouldBe OpfsFailures.fileFailureOf(BrowserFailure.Failed, FileOperation.Write)
            file.writable.writeFailure = null
            file.factsFailure = BrowserFailure.Failed
            (channel.flush() is ProviderResult.Failure) shouldBe true
            file.factsFailure = null
            channel.close() shouldBe DONE
            file.text() shouldBe "abcd"
        }

        test("commits without a lock of the browser where it has none") {
            val unnamedLocks = FakeLocks()
            val unnamed = opened(locks = unnamedLocks, lockName = null)
            unnamed.append("cd".encodeToByteString())
            unnamed.flush() shouldBe DONE
            unnamedLocks.requests.size shouldBe 0
            val file = file()
            val refusing = FakeLocks().apply { failure = BrowserFailure.Unavailable }
            val refused = opened(file = file, locks = refusing)
            refused.append("cd".encodeToByteString())
            refused.flush() shouldBe DONE
            file.text() shouldBe "abcd"
        }

        test("answers unavailable once it or its provider was closed") {
            val channel = opened()
            channel.close() shouldBe DONE
            channel.close() shouldBe DONE
            channel.isClosed shouldBe true
            channel.append("x".encodeToByteString()) shouldBe
                ProviderResult.Failure(FileFailure.Unavailable("the channel was closed"))
            val provider = FakeLocks()
            val file = file()
            val orphan = opened(file = file) { provider.failure == null }
            orphan.append("x".encodeToByteString())
            provider.failure = BrowserFailure.Unavailable
            orphan.flush() shouldBe ProviderResult.Failure(OpfsFailures.closed)
            orphan.close() shouldBe DONE
            file.text() shouldBe KEPT
        }
    }
})
