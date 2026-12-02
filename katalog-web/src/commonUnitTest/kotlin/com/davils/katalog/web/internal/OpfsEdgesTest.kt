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
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.failureOrNull
import com.davils.katalog.core.provider.getOrNull
import com.davils.katalog.web.OpfsProvider
import com.davils.katalog.web.internal.fixture.BrowserTab
import com.davils.katalog.web.internal.fixture.FakeDirectory
import com.davils.katalog.web.internal.fixture.FakeFile
import com.davils.katalog.web.opfsProvider
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.yield
import kotlinx.io.bytestring.encodeToByteString

private const val SIZE: Int = 10
private const val CHUNK: Int = 4
private const val LIMIT: Long = 1L shl 20
private const val SMALL_QUOTA: Long = 6
private const val LONG_NAME_LENGTH: Int = 250
private const val LONG_DEPTH: Int = 5

private val A: RelativePath = RelativePath.parse("a.md")
private val TREE: RelativePath = RelativePath.parse("tree")
private val HELLO = "hello".encodeToByteString()

private fun sampleContent(): ByteArray = ByteArray(SIZE) { index -> index.toByte() }

private suspend fun OpfsProvider.put(path: RelativePath): ProviderResult<*> =
    write(path = path, chunks = flowOf(HELLO), mode = WriteMode.Replace, maxSize = LIMIT)

private suspend fun OpfsProvider.hintWhile(action: suspend () -> Unit): ProviderHint = coroutineScope {
    val hints = checkNotNull(watch().getOrNull())
    val hint = async(start = CoroutineStart.UNDISPATCHED) { hints.first() }
    yield()
    action()
    hint.await()
}

class OpfsEdgesTest : FunSpec({
    context("a copy of a file") {
        test("carries the content into the target") {
            val source = FakeFile().apply { content = sampleContent() }
            val target = FakeFile()

            OpfsTransfers.copy(source = source, target = target) shouldBe BrowserResult.Ok(Unit)
            target.content shouldBe source.content
        }

        test("aborts on a refused read, a change, a refused write or a missing source") {
            val unreadable = FakeFile().apply {
                content = sampleContent()
                readFailure = BrowserFailure.NotAllowed
            }
            val changing = FakeFile().apply {
                content = sampleContent()
                changeAtRead = 1
            }
            val unstated = FakeFile().apply { factsFailure = BrowserFailure.NotFound }
            val unwritable = FakeFile().apply { writable.writeFailure = BrowserFailure.QuotaExceeded }
            val target = FakeFile()

            OpfsTransfers.copy(unreadable, target) shouldBe BrowserResult.Failed(BrowserFailure.NotAllowed)
            OpfsTransfers.copy(changing, target) shouldBe BrowserResult.Failed(BrowserFailure.Changed)
            OpfsTransfers.copy(unstated, target) shouldBe BrowserResult.Failed(BrowserFailure.NotFound)
            OpfsTransfers.copy(source = FakeFile().apply { content = sampleContent() }, target = unwritable) shouldBe
                BrowserResult.Failed(BrowserFailure.QuotaExceeded)
            target.writable.isAborted shouldBe true
            target.content.size shouldBe 0
        }

        test("aborts when the read throws") {
            val source = FakeFile().apply {
                content = sampleContent()
                isThrowing = true
            }
            val target = FakeFile()

            shouldThrow<IllegalStateException> { OpfsTransfers.copy(source = source, target = target) }
            target.writable.isAborted shouldBe true
        }
    }

    context("a ranged read") {
        test("stops at a chunk shorter than asked for") {
            val file = FakeFile().apply {
                content = sampleContent()
                shortBy = 1
            }
            val chunks = flow {
                OpfsReads.emitRange(collector = this, file = file, offset = 0, length = null, chunkSize = CHUNK)
            }

            chunks.toList().size shouldBe 1
        }
    }

    context("a listing") {
        test("leaves out a file that vanished after it was listed") {
            val directory = FakeDirectory().apply {
                listing = OpfsListing(
                    entries = listOf(OpfsEntry("ghost", OpfsEntryKind.File)),
                    hasMore = false,
                    refused = 0,
                )
            }
            val tree = OpfsTree(BrowserTab().opfs, RelativePath.EMPTY)

            tree.entriesOf(directory) shouldBe BrowserResult.Ok(emptyList())
        }
    }

    context("the space left") {
        test("is zero where the browser cannot estimate it") {
            OpfsTree(UnavailableBrowser, RelativePath.EMPTY).remainingBytes() shouldBe 0
        }

        test("is never negative") {
            val tab = BrowserTab()
            tab.provider().put(A)
            tab.opfs.quota = 1

            OpfsTree(tab.opfs, RelativePath.EMPTY).remainingBytes() shouldBe 0
        }
    }

    context("the provider") {
        test("refuses to write the root") {
            val provider = BrowserTab().provider()

            provider.put(RelativePath.EMPTY).failureOrNull() shouldBe
                FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
        }

        test("keeps the source of a copied move when the copy runs out of quota") {
            val tab = BrowserTab()
            val provider = tab.provider()
            provider.put(A)
            provider.put(TREE.child("b.md"))
            tab.opfs.isMoveSupported = false
            tab.opfs.quota = SMALL_QUOTA + HELLO.size

            val file = provider.move(source = A, target = RelativePath.parse("c.md"), isOverwriting = false)
            val tree = provider.move(source = TREE, target = RelativePath.parse("copy"), isOverwriting = false)

            file.failureOrNull() shouldBe OpfsFailures.quotaExceeded(actual = 0, allowed = 0)
            tree.failureOrNull() shouldBe OpfsFailures.quotaExceeded(actual = 0, allowed = 0)
            provider.attributes(RelativePath.parse("copy")).failureOrNull() shouldBe FileFailure.NotFound
            provider.attributes(A).getOrNull()?.size shouldBe HELLO.size.toLong()
        }

        test("watches without channels where the browser has none or refuses to listen") {
            val silent = BrowserTab()
            val refusing = BrowserTab().apply { hub.isRefusingListeners = true }
            val withoutChannels = opfsProvider {
                seams = OpfsSeams(backend = silent.opfs, broadcast = UnavailableBrowser, observers = UnavailableBrowser)
            }
            val refused = refusing.provider()

            withoutChannels.hintWhile { withoutChannels.put(A) } shouldBe ProviderHint.Touched(A)
            refused.hintWhile { refused.put(A) } shouldBe ProviderHint.Touched(A)
        }

        test("has no channel and no lock where the root is too long to name them") {
            val tab = BrowserTab()
            val root = List(LONG_DEPTH) { index -> "$index".padEnd(LONG_NAME_LENGTH, 'r') }.joinToString("/")
            val provider = tab.provider(root = root)
            provider.put(A)

            tab.hub.posted.shouldBeEmpty()
        }
    }
})
