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

package com.davils.katalog.web

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.failureOrNull
import com.davils.katalog.core.provider.getOrNull
import com.davils.katalog.web.internal.OpfsFailures
import com.davils.katalog.web.internal.fixture.BrowserTab
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val LIMIT: Long = 1L shl 20
private const val SMALL_QUOTA: Long = 3
private const val INVALID_NAME: String = """a\b"""
private const val LONG_NAME_LENGTH: Int = 250
private const val LONG_DEPTH: Int = 5

private val A: RelativePath = RelativePath.parse("a.md")
private val B: RelativePath = RelativePath.parse("b.md")
private val INVALID: RelativePath = RelativePath.parse(INVALID_NAME)
private val BELOW_A: RelativePath = RelativePath.parse("a.md/x")
private val HELLO = "hello".encodeToByteString()
private val fileInPath = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)

private suspend fun OpfsProvider.put(path: RelativePath): ProviderResult<*> =
    write(path = path, chunks = flowOf(HELLO), mode = WriteMode.Replace, maxSize = LIMIT)

private fun longPath(): RelativePath = RelativePath.of(
    List(LONG_DEPTH) { index -> "$index".padEnd(LONG_NAME_LENGTH, 'n') },
)

class OpfsProviderTest : FunSpec({
    context("writing") {
        test("refuses a parent that is a file") {
            val provider = BrowserTab().provider()
            provider.put(A)
            provider.put(B)

            provider.put(BELOW_A).failureOrNull() shouldBe fileInPath
            provider.createDirectory(BELOW_A).failureOrNull() shouldBe fileInPath
            provider.move(source = B, target = BELOW_A, isOverwriting = false).failureOrNull() shouldBe fileInPath
        }

        test("reports a full quota and leaves no new file behind") {
            val tab = BrowserTab()
            val provider = tab.provider()
            tab.opfs.quota = SMALL_QUOTA

            provider.put(A).failureOrNull() shouldBe FileFailure.LimitExceeded(
                limit = FileLimit.StorageSpace,
                actual = HELLO.size.toLong(),
                allowed = SMALL_QUOTA,
            )
            provider.attributes(A).failureOrNull() shouldBe FileFailure.NotFound
        }

        test("is unsupported where the browser has no writable files") {
            val tab = BrowserTab()
            val provider = tab.provider()
            provider.put(A)
            tab.opfs.isWritableSupported = false
            tab.opfs.isMoveSupported = false

            provider.put(B).failureOrNull() shouldBe FileFailure.Unsupported(FileOperation.Write)
            provider.attributes(B).failureOrNull() shouldBe FileFailure.NotFound
            provider.move(source = A, target = B, isOverwriting = false).failureOrNull() shouldBe
                FileFailure.Unsupported(FileOperation.Move)
            provider.attributes(A).getOrNull()?.size shouldBe HELLO.size.toLong()
        }
    }

    context("names") {
        test("that the origin private file system refuses are refused before any work") {
            val provider = BrowserTab().provider()

            provider.put(INVALID).failureOrNull() shouldBe FileFailure.Unsupported(FileOperation.Write)
            provider.createDirectory(INVALID).failureOrNull() shouldBe FileFailure.Unsupported(FileOperation.Create)
            provider.attributes(INVALID).failureOrNull() shouldBe FileFailure.NotFound
            provider.list(INVALID).failureOrNull() shouldBe FileFailure.NotFound
            provider.delete(INVALID).failureOrNull() shouldBe FileFailure.NotFound
            provider.move(source = INVALID, target = B, isOverwriting = false).failureOrNull() shouldBe
                FileFailure.NotFound
            provider.move(source = A, target = INVALID, isOverwriting = false).failureOrNull() shouldBe
                FileFailure.Unsupported(FileOperation.Move)
        }

        test("of the root are neither deleted nor moved") {
            val provider = BrowserTab().provider()

            provider.delete(RelativePath.EMPTY).failureOrNull() shouldBe FileFailure.Unsupported(FileOperation.Delete)
            provider.move(source = RelativePath.EMPTY, target = B, isOverwriting = false).failureOrNull() shouldBe
                FileFailure.TargetInsideSource
            provider.createDirectory(RelativePath.EMPTY).getOrNull()?.kind shouldBe FileKind.Directory
        }

        test("too long for a lock name make the lock unsupported") {
            val provider = BrowserTab().provider()
            val long = longPath()
            provider.put(long)

            provider.lock(long, isShared = false, timeout = Duration.ZERO).failureOrNull() shouldBe
                FileFailure.Unsupported(FileOperation.Lock)
        }
    }

    context("moving") {
        test("refuses to overwrite a directory that is not empty") {
            val provider = BrowserTab().provider()
            provider.put(A)
            provider.put(RelativePath.parse("full/x.md"))

            val moved = provider.move(source = A, target = RelativePath.parse("full"), isOverwriting = true)

            moved.failureOrNull() shouldBe FileFailure.NotEmpty
        }
    }

    context("locking") {
        test("gives up after the timeout") {
            val provider = BrowserTab().provider()
            provider.put(A)
            val held = provider.lock(A, isShared = false, timeout = Duration.ZERO).getOrNull()

            provider.lock(A, isShared = true, timeout = 1.seconds).failureOrNull() shouldBe FileFailure.Locked
            held?.isShared shouldBe false
            held?.toString() shouldContain "isHeld=true"
        }
    }

    context("the storage of the origin") {
        test("reports its usage and its persistence") {
            val tab = BrowserTab()
            val provider = tab.provider()
            provider.put(A)

            provider.usage().getOrNull() shouldBe OpfsUsage(
                usedBytes = HELLO.size.toLong(),
                quotaBytes = Long.MAX_VALUE,
            )
            provider.isPersisted().getOrNull() shouldBe false
            provider.requestPersistence().getOrNull() shouldBe true
            provider.isPersisted().getOrNull() shouldBe true
        }
    }

    context("closing") {
        test("answers unavailable afterwards, publishes nothing and closes twice without harm") {
            val tab = BrowserTab()
            val provider = tab.provider()
            provider.put(A)
            provider.close()
            provider.close()

            provider.isClosed shouldBe true
            provider.put(B).failureOrNull() shouldBe FileFailure.Unavailable(OpfsFailures.CLOSED)
            provider.usage().failureOrNull() shouldBe FileFailure.Unavailable(OpfsFailures.CLOSED)
            tab.hub.openPorts shouldBe 0
            provider.toString() shouldContain "isClosed=true"
        }
    }
})
