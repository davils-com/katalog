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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.WatchEvent
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

private val ROOT: FilePath = FilePath.parse("/watched", PathStyle.Posix)
private val FIRST: List<WatchEvent> = listOf(WatchEvent.Created(ROOT.resolve("a")))
private val SECOND: List<WatchEvent> = listOf(WatchEvent.Deleted(ROOT.resolve("a")))
private val NOTHING: List<WatchEvent> = emptyList()

private fun ChangingBackend.rooted(watch: WatchHandle, grace: Duration = 1.hours): WatchHandle {
    val opened = RootedWatch.opened(backend = this, root = ROOT, grace = grace) { Raw.Ok(watch) }
    return checkNotNull(opened.valueOrNull())
}

private fun WatchHandle.polled(times: Int): List<Any?> = List(times) {
    val read = next(timeoutMillis = 0)
    read.errorOrNull() ?: read.valueOrNull()
}

class RootedWatchTest : FunSpec({
    context("a watch whose directory stays") {
        test("hands on what it reads, its failure and its close") {
            val watch = FakeWatch(listOf(Raw.Ok(FIRST), Raw.Ok(NOTHING), FileError.LimitExceeded.failed()))
            val rooted = ChangingBackend().rooted(watch)

            rooted.polled(times = 3) shouldContainExactly listOf(FIRST, NOTHING, FileError.LimitExceeded)
            watch.isClosed shouldBe false
            rooted.close()
            watch.isClosed shouldBe true
        }

        test("goes on while the directory cannot be looked up for another reason") {
            val backend = ChangingBackend()
            val rooted = backend.rooted(FakeWatch(List(3) { Raw.Ok(NOTHING) }))

            backend.found = FileError.AccessDenied.failed()

            rooted.polled(times = 3) shouldContainExactly listOf(NOTHING, NOTHING, NOTHING)
        }
    }

    context("a watch whose directory is gone") {
        listOf(
            "missing" to FileError.NotFound.failed(),
            "a file" to FileError.NotDirectory.failed(),
            "another directory" to directoryOf("1:2"),
        ).forEach { [name, found] ->
            test("delivers what is left and fails when its path is $name") {
                val backend = ChangingBackend()
                val rooted = backend.rooted(FakeWatch(listOf(Raw.Ok(FIRST), Raw.Ok(SECOND), Raw.Ok(NOTHING))))

                backend.found = found

                rooted.polled(times = 3) shouldContainExactly listOf(FIRST, SECOND, FileError.NotFound)
            }
        }

        test("fails after its grace although changes keep coming") {
            val backend = ChangingBackend()
            val rooted = backend.rooted(FakeWatch(listOf(Raw.Ok(FIRST), Raw.Ok(SECOND))), grace = Duration.ZERO)

            backend.found = FileError.NotFound.failed()

            rooted.polled(times = 3) shouldContainExactly listOf(FIRST, FileError.NotFound, FileError.NotFound)
        }

        test("hands on the failure of the watch while it is drained") {
            val backend = ChangingBackend()
            val rooted = backend.rooted(FakeWatch(listOf(Raw.Ok(FIRST), FileError.Closed.failed())))

            backend.found = FileError.NotFound.failed()

            rooted.polled(times = 2) shouldContainExactly listOf(FIRST, FileError.Closed)
        }
    }

    context("opening") {
        test("starts no watch on a missing directory and hands on why a watch cannot start") {
            val backend = ChangingBackend()
            val refused = RootedWatch.opened(backend, ROOT) { FileError.LimitExceeded.failed() }
            val opened = ArrayList<WatchHandle>()
            backend.found = FileError.NotFound.failed()

            val missing = RootedWatch.opened(backend, ROOT) {
                val watch = FakeWatch(emptyList())
                opened.add(watch)
                Raw.Ok(watch)
            }

            refused.errorOrNull() shouldBe FileError.LimitExceeded
            missing.errorOrNull() shouldBe FileError.NotFound
            opened shouldBe emptyList()
        }
    }
})
