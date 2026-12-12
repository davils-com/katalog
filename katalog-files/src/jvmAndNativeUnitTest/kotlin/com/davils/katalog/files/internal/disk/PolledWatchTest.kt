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
import com.davils.katalog.files.LocalFiles
import com.davils.katalog.files.WatchEvent
import com.davils.katalog.files.createDirectory
import com.davils.katalog.files.delete
import com.davils.katalog.files.directory
import com.davils.katalog.files.file
import com.davils.katalog.files.files
import com.davils.katalog.files.getOrThrow
import com.davils.katalog.files.scratch
import com.davils.katalog.files.writeText
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

private const val FILE_NAME: String = "a.txt"
private const val OTHER_NAME: String = "b.txt"
private const val LONGER_TEXT: String = "a longer content"
private val LIMITS = WatchLimits(capacity = 16, maxDirectories = 16, maxListEntries = 16)

class PolledWatchTest : FunSpec({
    val files = files()

    fun LocalFiles.watched(
        path: FilePath,
        isRecursive: Boolean = false,
        limits: WatchLimits = LIMITS,
        interval: Duration = Duration.ZERO
    ) = PolledWatch.opened(
        backend = backend,
        path = path,
        isRecursive = isRecursive,
        limits = limits,
        interval = interval,
    ) { }

    context("comparing scans") {
        test("reports a created, a changed and a deleted file") {
            files.scratch { directory ->
                val watch = watched(directory).getOrThrowRaw()
                val path = file(directory.resolve(FILE_NAME))
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Created(path))
                writeText(path, LONGER_TEXT).getOrThrow()
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Modified(path))
                delete(path).getOrThrow()
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Deleted(path))
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldBe emptyList()
                watch.close()
            }
        }

        test("descends only when recursive") {
            files.scratch { directory ->
                val sub = directory(directory.resolve("sub"))
                val flat = watched(directory).getOrThrowRaw()
                val deep = watched(directory, isRecursive = true).getOrThrowRaw()
                val nested = file(sub.resolve(FILE_NAME))

                val flatEvents = flat.next(timeoutMillis = 0).getOrThrowRaw()
                val deepEvents = deep.next(timeoutMillis = 0).getOrThrowRaw()

                flatEvents.any { event -> event.path == nested } shouldBe false
                deepEvents.contains(WatchEvent.Created(nested)) shouldBe true
                flat.close()
                deep.close()
            }
        }

        test("reports nothing for a file that did not change") {
            files.scratch { directory ->
                file(directory.resolve(FILE_NAME))
                val watch = watched(directory).getOrThrowRaw()
                val created = file(directory.resolve(OTHER_NAME))

                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Created(created))
                watch.close()
            }
        }

        test("waits for its interval before it scans again") {
            files.scratch { directory ->
                val watch = watched(directory, interval = 1.hours).getOrThrowRaw()
                file(directory.resolve(FILE_NAME))

                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldBe emptyList()
                watch.close()
            }
        }
    }

    context("bounds") {
        test("reports an overflow beyond its capacity") {
            files.scratch { directory ->
                val watch = watched(directory, limits = LIMITS.copy(capacity = 1)).getOrThrowRaw()
                file(directory.resolve("a"))
                file(directory.resolve("b"))

                val events = watch.next(timeoutMillis = 0)
                events.getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Overflow(directory))
                watch.close()
            }
        }

        test("refuses a tree beyond its directories") {
            files.scratch { directory ->
                createDirectory(directory.resolve("sub")).getOrThrow()

                watched(directory, isRecursive = true, limits = LIMITS.copy(maxDirectories = 1)).errorOrNull() shouldBe
                    FileError.LimitExceeded
            }
        }

        test("skips an entry it cannot read and waits for its default interval") {
            files.scratch { directory ->
                directory(directory.resolve(FILE_NAME))
                val unreadable = Alteration(
                    attributes = { name, found ->
                        FileError.AccessDenied.failed().takeIf { name == FILE_NAME } ?: found
                    },
                )
                val watch = PolledWatch
                    .opened(
                        backend = AlteredBackend(backend, unreadable),
                        path = directory,
                        isRecursive = true,
                        limits = LIMITS,
                    ) { }
                    .getOrThrowRaw()

                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldBe emptyList()
                watch.close()
            }
        }

        test("fails once closed and on a missing directory") {
            files.scratch { directory ->
                val watch = watched(directory).getOrThrowRaw()
                watch.close()
                watch.close()

                watch.next(timeoutMillis = 0).errorOrNull() shouldBe FileError.Closed
                watched(directory.resolve("missing")).errorOrNull() shouldBe FileError.NotFound
            }
        }
    }
})

private fun <T> Raw<T>.getOrThrowRaw(): T = when (this) {
    is Raw.Ok -> value
    is Raw.Failed -> throw AssertionError("expected a success but was $error")
}
