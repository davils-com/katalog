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

package com.davils.katalog.core.memory

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.getOrNull
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration

private const val FILE: String = "docs/a.md"
private const val TEXT: String = "hello"
private const val SMALL: Long = 4L
private const val LIMIT: Long = 1_000L
private const val STALLED_WRITES: Int = 6

private const val LAGGING_WRITES: Int = 4
private const val SEEDED_NODES: Int = 4

private const val EMPTY_DIRECTORY: String = "empty"

class MemoryProviderTest : FunSpec({
    context("seeding") {
        test("puts, reads back and tells what exists") {
            val provider = memoryProvider()
            provider.put(path = FILE, text = TEXT).getOrNull()?.size shouldBe TEXT.length.toLong()
            provider.textOf(FILE) shouldBe TEXT
            provider.textOf("docs") shouldBe null
            provider.exists("docs") shouldBe true
            provider.exists("missing") shouldBe false
            provider.directory(EMPTY_DIRECTORY).getOrNull()?.kind shouldBe FileKind.Directory
            provider.directory(FILE).shouldBeInstanceOf<ProviderResult.Failure>()
            provider.size shouldBe SEEDED_NODES
            provider.bytes shouldBe TEXT.length.toLong()
            provider.toString() shouldBe "MemoryProvider(size=4, bytes=5, isClosed=false)"
        }

        test("refuses a seed past its own bounds") {
            val provider = memoryProvider {
                maxFileSize = SMALL
                maxNodes = 2
            }
            provider.put(path = "a", text = TEXT) shouldBe ProviderResult.Failure(
                FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = 5L, allowed = SMALL),
            )
            provider.put(path = "a", text = "1234").shouldBeInstanceOf<ProviderResult.Success<*>>()
            provider.put(path = "b", text = "1").shouldBeInstanceOf<ProviderResult.Failure>()
            provider.directory("c/d").shouldBeInstanceOf<ProviderResult.Failure>()
        }

        test("refuses bounds past their ceilings") {
            shouldThrow<ValidationException> { memoryProvider { maxNodes = 0 } }
            memoryProvider { hintCapacity = 1 }.configuration.hintCapacity shouldBe 1
            memoryProvider().configuration.toString() shouldBe
                "MemoryProviderConfiguration(maxFileSize=67108864, maxTotalBytes=268435456, maxNodes=100000, " +
                "hintCapacity=256)"
        }
    }

    context("writing") {
        test("never takes more bytes than its own largest size") {
            val provider = memoryProvider { maxFileSize = SMALL }
            val written = provider.write(
                path = RelativePath.parse("a"),
                chunks = flowOf(TEXT.encodeToByteString()),
                mode = WriteMode.Replace,
                maxSize = LIMIT,
            )
            written shouldBe ProviderResult.Failure(
                FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = 5L, allowed = SMALL),
            )
        }

        test("refuses a write past its total bytes") {
            val provider = memoryProvider { maxTotalBytes = SMALL }
            provider.put(path = "a", text = "1234").shouldBeInstanceOf<ProviderResult.Success<*>>()
            provider.put(
                path = "b",
                text = "1",
            ) shouldBe ProviderResult.Failure(FileFailure.Unavailable("the memory provider is full"))
            provider.put(path = "a", text = "4321").shouldBeInstanceOf<ProviderResult.Success<*>>()
        }

        test("refuses to write or delete the root") {
            val provider = memoryProvider()
            val written2 = provider.write(
                path = RelativePath.EMPTY,
                chunks = flowOf(),
                mode = WriteMode.Replace,
                maxSize = LIMIT,
            )
            written2.shouldBeInstanceOf<ProviderResult.Failure>()
            provider.delete(RelativePath.EMPTY).shouldBeInstanceOf<ProviderResult.Failure>()
            provider.move(
                source = RelativePath.parse("x"),
                target = RelativePath.EMPTY,
                isOverwriting = false,
            ) shouldBe ProviderResult.Failure(FileFailure.NotFound)
        }

        test("refuses to write below a file") {
            val provider = memoryProvider()
            provider.put(path = "a", text = TEXT)
            provider.put(path = "a/b", text = TEXT) shouldBe ProviderResult.Failure(
                FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File),
            )
        }

        test("replaces an empty directory by a move but no other") {
            val provider = memoryProvider()
            provider.put(path = "a", text = TEXT)
            provider.directory(EMPTY_DIRECTORY)
            val moved = provider.move(
                source = RelativePath.parse("a"),
                target = RelativePath.parse(EMPTY_DIRECTORY),
                isOverwriting = true,
            )
            moved.getOrNull()?.kind shouldBe FileKind.File
            val moved2 = provider.move(
                source = RelativePath.parse(EMPTY_DIRECTORY),
                target = RelativePath.parse("x/y"),
                isOverwriting = false,
            )
            moved2.getOrNull()?.kind shouldBe FileKind.File
        }
    }

    context("placing") {
        test("appends to a missing file and refuses to delete below a file or a missing directory") {
            val provider = memoryProvider()
            val appended = provider.write(
                path = RelativePath.parse("new"),
                chunks = flowOf(TEXT.encodeToByteString()),
                mode = WriteMode.Append,
                maxSize = LIMIT,
            )
            appended.getOrNull()?.size shouldBe TEXT.length.toLong()
            provider.write(
                path = RelativePath.parse("new"),
                chunks = flowOf("!".encodeToByteString()),
                mode = WriteMode.Append,
                maxSize = LIMIT,
            )
            provider.textOf("new") shouldBe "$TEXT!"
            provider.delete(RelativePath.parse("new/b")) shouldBe ProviderResult.Failure(FileFailure.NotFound)
            provider.delete(RelativePath.parse("missing/b")) shouldBe ProviderResult.Failure(FileFailure.NotFound)
        }

        test("moves over a file but never over a filled directory") {
            val provider = memoryProvider()
            provider.put(path = "a", text = TEXT)
            provider.put(path = "b", text = "old")
            provider.put(path = "full/x", text = TEXT)
            provider.move(
                source = RelativePath.parse("a"),
                target = RelativePath.parse("full"),
                isOverwriting = true,
            ) shouldBe
                ProviderResult.Failure(FileFailure.NotEmpty)
            val moved3 = provider.move(
                source = RelativePath.parse("a"),
                target = RelativePath.parse("b"),
                isOverwriting = true,
            )
            moved3.getOrNull()?.size shouldBe
                TEXT.length.toLong()
            provider.textOf("b") shouldBe TEXT
            provider.move(
                source = RelativePath.parse("b"),
                target = RelativePath.parse("b/c"),
                isOverwriting = false,
            ) shouldBe
                ProviderResult.Failure(FileFailure.TargetInsideSource)
        }
    }

    context("closing") {
        test("refuses every read after it was closed") {
            val provider = memoryProvider()
            provider.put(path = FILE, text = TEXT)
            provider.close()
            provider.isClosed shouldBe true
            val reading = provider.read(path = RelativePath.parse(FILE), offset = 0L, length = null, chunkSize = 1)
            val chunks = reading.toList()
            chunks.single().shouldBeInstanceOf<ProviderResult.Failure>()
            val locked = provider.lock(RelativePath.parse(FILE), isShared = true, timeout = Duration.ZERO)
            locked.shouldBeInstanceOf<ProviderResult.Failure>()
        }
    }

    context("watching") {
        test("tells a resynchronisation and ends with the provider") {
            val provider = memoryProvider()
            val hints = (provider.watch() as ProviderResult.Success).value
            val received = async(start = CoroutineStart.UNDISPATCHED) { hints.take(2).toList() }
            yield()
            provider.resync()
            provider.close()
            received.await().first() shouldBe ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true)
        }

        test("tells a lagging watcher to resynchronise") {
            val provider = memoryProvider { hintCapacity = 1 }
            val hints = (provider.watch() as ProviderResult.Success).value
            val first = async(start = CoroutineStart.UNDISPATCHED) { hints.first() }
            repeat(LAGGING_WRITES) { index -> provider.put(path = "f$index", text = TEXT) }
            first.await().shouldBeInstanceOf<ProviderHint.Touched>()
        }

        test("keeps telling a stalled watcher to resynchronise") {
            val provider = memoryProvider { hintCapacity = 1 }
            val hints = (provider.watch() as ProviderResult.Success).value
            val stalled = launch(start = CoroutineStart.UNDISPATCHED) { hints.collect { awaitCancellation() } }
            repeat(STALLED_WRITES) { index -> provider.put(path = "f$index", text = TEXT) }
            provider.size shouldBe STALLED_WRITES + 1
            stalled.cancel()
        }
    }
})
