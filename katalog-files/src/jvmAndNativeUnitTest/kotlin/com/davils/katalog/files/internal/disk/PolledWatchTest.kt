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

import com.davils.katalog.files.Disk
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.WatchEvent
import com.davils.katalog.files.created
import com.davils.katalog.files.delete
import com.davils.katalog.files.disk
import com.davils.katalog.files.info
import com.davils.katalog.files.scratch
import com.davils.katalog.files.write
import com.davils.katalog.files.written
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

private const val FILE_NAME: String = "a.txt"
private const val OTHER_NAME: String = "b.txt"
private const val LONGER_TEXT: String = "a longer content"
private val LIMITS = WatchLimits(capacity = 16, maxDirectories = 16, maxListEntries = 16)

private val withoutKeys: Alteration = Alteration(
    attributes = { _, found -> found.map { attributes -> attributes.altered(key = null) } },
)

class PolledWatchTest : FunSpec({
    val local = disk()

    fun Disk.watched(
        path: FilePath,
        isRecursive: Boolean = false,
        limits: WatchLimits = LIMITS,
        interval: Duration = Duration.ZERO,
    ) = PolledWatch.opened(
        backend = backend,
        path = path,
        isRecursive = isRecursive,
        limits = limits,
        interval = interval,
    ) { }

    context("comparing scans") {
        test("reports a created, a changed and a deleted file") {
            local.scratch { directory ->
                val watch = watched(directory.path).getOrThrowRaw()
                val file = directory.written(FILE_NAME)
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Created(file.path))
                file.write(LONGER_TEXT)
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly
                    listOf(WatchEvent.Modified(file.path))
                file.delete()
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Deleted(file.path))
                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldBe emptyList()
                watch.close()
            }
        }

        test("pairs a renamed file with a key into a move and reports it twice without a key") {
            local.scratch { directory ->
                val file = directory.written(FILE_NAME)
                val target = directory.file(OTHER_NAME)
                val watch = watched(directory.path).getOrThrowRaw()
                val keylessDisk = altered(withoutKeys)
                val keyless = keylessDisk.watched(directory.path).getOrThrowRaw()
                val hasKey = file.info().key != null
                file.moveTo(target)

                val expected = listOf(WatchEvent.Moved(from = file.path, path = target.path)).takeIf { hasKey }
                    ?: listOf(WatchEvent.Created(target.path), WatchEvent.Deleted(file.path))
                val seen = watch.next(timeoutMillis = 0).getOrThrowRaw()
                val seenWithoutKeys = keyless.next(timeoutMillis = 0).getOrThrowRaw()
                seen.toSet() shouldBe expected.toSet()
                seenWithoutKeys.toSet() shouldBe
                    setOf(WatchEvent.Created(target.path), WatchEvent.Deleted(file.path))
                watch.close()
                keyless.close()
            }
        }

        test("descends only when recursive") {
            local.scratch { directory ->
                val sub = directory.created("sub")
                val flat = watched(directory.path).getOrThrowRaw()
                val deep = watched(directory.path, isRecursive = true).getOrThrowRaw()
                val nested = sub.written(FILE_NAME)

                val flatEvents = flat.next(timeoutMillis = 0).getOrThrowRaw()
                val deepEvents = deep.next(timeoutMillis = 0).getOrThrowRaw()

                flatEvents.any { event -> event.path == nested.path } shouldBe false
                deepEvents.contains(WatchEvent.Created(nested.path)) shouldBe true
                flat.close()
                deep.close()
            }
        }

        test("reports nothing for a file that did not change") {
            local.scratch { directory ->
                directory.written(FILE_NAME)
                val watch = watched(directory.path).getOrThrowRaw()
                val created = directory.written(OTHER_NAME)

                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldContainExactly
                    listOf(WatchEvent.Created(created.path))
                watch.close()
            }
        }

        test("waits for its interval before it scans again") {
            local.scratch { directory ->
                val watch = watched(directory.path, interval = 1.hours).getOrThrowRaw()
                directory.written(FILE_NAME)

                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldBe emptyList()
                watch.close()
            }
        }
    }

    context("bounds") {
        test("reports an overflow beyond its capacity") {
            local.scratch { directory ->
                val watch = watched(directory.path, limits = LIMITS.copy(capacity = 1)).getOrThrowRaw()
                directory.written("a")
                directory.written("b")

                val events = watch.next(timeoutMillis = 0)
                events.getOrThrowRaw() shouldContainExactly listOf(WatchEvent.Overflow(directory.path))
                watch.close()
            }
        }

        test("refuses a tree beyond its directories") {
            local.scratch { directory ->
                directory.created("sub")

                val refused = watched(directory.path, isRecursive = true, limits = LIMITS.copy(maxDirectories = 1))
                refused.errorOrNull() shouldBe FileError.LimitExceeded
            }
        }

        test("skips an entry it cannot read and waits for its default interval") {
            local.scratch { directory ->
                directory.created(FILE_NAME)
                val unreadable = Alteration(
                    attributes = { name, found ->
                        FileError.AccessDenied.failed().takeIf { name == FILE_NAME } ?: found
                    },
                )
                val watch = PolledWatch
                    .opened(
                        backend = AlteredBackend(backend, unreadable),
                        path = directory.path,
                        isRecursive = true,
                        limits = LIMITS,
                    ) { }
                    .getOrThrowRaw()

                watch.next(timeoutMillis = 0).getOrThrowRaw() shouldBe emptyList()
                watch.close()
            }
        }

        test("skips a directory that vanishes before it is listed") {
            local.scratch { directory ->
                val sub = directory.created("sub")
                val listed = ArrayList<FileError?>()
                val vanishing = Alteration(
                    names = { names ->
                        val isNested = listed.size % 2 == 1
                        val found = FileError.NotFound.failed().takeIf { isNested } ?: names()
                        listed.add(found.errorOrNull())
                        found
                    },
                )
                val opened = altered(vanishing).watched(directory.path, isRecursive = true)
                val watch = opened.getOrThrowRaw()
                val file = directory.written(FILE_NAME)

                val events = watch.next(timeoutMillis = 0).getOrThrowRaw()

                events.contains(WatchEvent.Created(file.path)) shouldBe true
                events.contains(WatchEvent.Deleted(sub.path)) shouldBe false
                listed shouldContainExactly listOf(null, FileError.NotFound, null, FileError.NotFound)
                watch.close()
            }
        }

        test("fails when a directory cannot be listed and when the watched directory is gone") {
            local.scratch { directory ->
                directory.created("sub")
                val calls = ArrayList<Unit>()
                val failing = Alteration(
                    names = { names ->
                        calls.add(Unit)
                        FileError.Failed.failed().takeIf { calls.size > 1 } ?: names()
                    },
                )
                val gone = Alteration(names = { FileError.NotFound.failed() })

                val unlisted = altered(failing).watched(directory.path, isRecursive = true)
                val missing = altered(gone).watched(directory.path, isRecursive = true)

                unlisted.errorOrNull() shouldBe FileError.Failed
                missing.errorOrNull() shouldBe FileError.NotFound
            }
        }

        test("fails once the watched directory is deleted or moved away") {
            local.scratch { directory ->
                val deleted = directory.created("deleted")
                val moved = directory.created("moved")
                val watches = listOf(deleted, moved).map { root -> watched(root.path).getOrThrowRaw() }

                deleted.delete()
                moved.moveTo(directory.directory("elsewhere"))

                watches.map { watch -> watch.next(timeoutMillis = 0).errorOrNull() } shouldContainExactly
                    listOf(FileError.NotFound, FileError.NotFound)
                watches.forEach { watch -> watch.close() }
            }
        }

        test("fails once closed and on a missing directory") {
            local.scratch { directory ->
                val watch = watched(directory.path).getOrThrowRaw()
                watch.close()
                watch.close()

                watch.next(timeoutMillis = 0).errorOrNull() shouldBe FileError.Closed
                watched(directory.path.resolve("missing")).errorOrNull() shouldBe FileError.NotFound
            }
        }
    }
})

private fun <T> Raw<T>.getOrThrowRaw(): T = when (this) {
    is Raw.Ok -> value
    is Raw.Failed -> throw AssertionError("expected a success but was $error")
}
