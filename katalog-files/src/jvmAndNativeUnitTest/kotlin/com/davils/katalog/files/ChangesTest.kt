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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.FakeBackend
import com.davils.katalog.files.internal.disk.FakeDirectory
import com.davils.katalog.files.internal.disk.FakeWatch
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.attributesOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val PATIENCE = 30.seconds
private val RETRY = 200.milliseconds
private const val FILE_NAME: String = "a.txt"

private suspend fun Flow<Change>.awaitingRepeated(
    predicate: (Change) -> Boolean,
    first: suspend () -> Unit,
    again: suspend () -> Unit,
): Change = withTimeout(PATIENCE) {
    coroutineScope {
        val found = async(start = CoroutineStart.UNDISPATCHED) { first(predicate) }
        first()
        while (!found.isCompleted) {
            again()
            delay(RETRY)
        }
        found.await()
    }
}

private suspend fun Flow<Change>.awaiting(predicate: (Change) -> Boolean, action: suspend () -> Unit): Change =
    withTimeout(PATIENCE) {
        coroutineScope {
            val found = async(start = CoroutineStart.UNDISPATCHED) { first(predicate) }
            action()
            found.await()
        }
    }

class ChangesTest : FunSpec({
    onEveryBackend { disk ->
        context("watching a directory") {
            test("reports a created file") {
                disk.scratch { directory ->
                    val created = directory.file(FILE_NAME)

                    val change = directory.changes().awaiting({ change -> change.path == created.path }) {
                        created.write(CONTENT) { fast() }
                    }

                    (change is Change.Created || change is Change.Modified) shouldBe true
                    change.toString().isNotEmpty() shouldBe true
                }
            }

            test("reports a deleted file") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    val deleted = Change.Deleted(file.path)
                    val change = directory.changes().awaiting({ change -> change == deleted }) {
                        file.delete()
                    }

                    change shouldBe deleted
                }
            }

            test("reports a file in a directory created below a recursive watch") {
                disk.scratch { directory ->
                    val sub = directory.directory("sub")
                    val nested = sub.file("b.txt")

                    val feed = directory.changes(recursive = true)
                    val change = feed.awaitingRepeated(
                        predicate = { change -> change.path == nested.path },
                        first = { sub.create() },
                        again = { nested.write(CONTENT) { fast() } },
                    )

                    change.path shouldBe nested.path
                }
            }

            test("reports the changes of one file only") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val other = directory.file("b.txt")

                    val change = file.changes().awaiting({ true }) {
                        other.write(CONTENT) { fast() }
                        file.delete()
                    }

                    change.path shouldBe file.path
                }
            }

            test("refuses a file as the directory and a missing file") {
                disk.scratch { directory ->
                    directory.written("a")

                    val notDirectory = directory.directory("a").changes()
                    val missing = directory.directory("missing").changes()
                    failing(FileError.NotDirectory) { notDirectory.first() }
                    failing(FileError.NotFound) { missing.first() }
                }
            }
        }
    }

    context("translating events") {
        val path = FilePath.parse("/watched", PathStyle.Posix)

        fun diskOver(watch: FakeWatch): Disk = Disk(
            configuration = disk().configuration,
            backend = FakeBackend(
                style = PathStyle.Posix,
                directory = FakeDirectory(found = Raw.Ok(attributesOf(type = FileType.Directory))),
                watched = Raw.Ok(watch),
            ),
        )

        test("skips empty batches, turns events into changes and ends with the failure of the watch") {
            val events = listOf(
                WatchEvent.Created(path.resolve("a")),
                WatchEvent.Modified(path.resolve("a")),
                WatchEvent.Moved(from = path.resolve("a"), path = path.resolve("b")),
                WatchEvent.Deleted(path.resolve("b")),
                WatchEvent.Overflow(path),
            )
            val disk = diskOver(FakeWatch(listOf(Raw.Ok(emptyList()), Raw.Ok(events))))

            val feed = disk.directory(path).changes()
            val changes = feed.take(events.size).toList()

            changes.map { change -> change::class.simpleName } shouldContainExactly
                listOf("Created", "Modified", "Moved", "Deleted", "Overflow")
            changes.map { change -> change.path } shouldContainExactly events.map { event -> event.path }
            (changes[2] as Change.Moved).from shouldBe path.resolve("a")
            changes[2].toString() shouldContain "\"/watched/a\""
            val closed = diskOver(FakeWatch(emptyList())).directory(path)
            failing(FileError.Closed) { closed.changes().first() }
        }

        test("refuses a watch of an entry that is no directory") {
            val disk = Disk(
                configuration = disk().configuration,
                backend = FakeBackend(
                    style = PathStyle.Posix,
                    directory = FakeDirectory(found = Raw.Ok(attributesOf())),
                    watched = Raw.Ok(FakeWatch(emptyList())),
                ),
            )

            val feed = disk.directory(path).changes()
            failing(FileError.NotDirectory) { feed.first() }
        }

        test("keeps for a file what names it, its old name or an overflow") {
            val file = path.resolve("a")
            val events = listOf(
                WatchEvent.Created(path.resolve("b")),
                WatchEvent.Modified(file),
                WatchEvent.Moved(from = file, path = path.resolve("c")),
                WatchEvent.Overflow(path),
            )
            val disk = diskOver(FakeWatch(listOf(Raw.Ok(events))))

            val feed = disk.file(file).changes()
            val changes = feed.take(3).toList()

            changes.map { change -> change::class.simpleName } shouldContainExactly
                listOf("Modified", "Moved", "Overflow")
        }

        test("tells changes of another kind or path apart") {
            val other = path.resolve("b")
            val changes = listOf(
                Change.Created(path),
                Change.Modified(path),
                Change.Deleted(path),
                Change.Moved(from = path, path = path),
                Change.Overflow(path),
            )

            changes.map { change -> changes.count { candidate -> candidate == change } } shouldBe listOf(1, 1, 1, 1, 1)
            Change.Created(path) shouldNotBe Change.Created(other)
            Change.Modified(path) shouldNotBe Change.Modified(other)
            Change.Deleted(path) shouldNotBe Change.Deleted(other)
            Change.Overflow(path) shouldNotBe Change.Overflow(other)
            Change.Moved(from = path, path = path) shouldNotBe Change.Moved(from = other, path = path)
            Change.Moved(from = path, path = path) shouldNotBe Change.Moved(from = path, path = other)
            WatchEvent.Moved(from = path, path = path) shouldNotBe WatchEvent.Moved(from = other, path = path)
            WatchEvent.Moved(from = path, path = path) shouldNotBe WatchEvent.Moved(from = path, path = other)
            WatchEvent.Moved(from = path, path = path) shouldNotBe WatchEvent.Created(path)
        }

        test("compares changes by value") {
            val created = Change.Created(path)
            created shouldBe Change.Created(path)
            created.hashCode() shouldBe Change.Created(path).hashCode()
            Change.Moved(from = path, path = path) shouldBe Change.Moved(from = path, path = path)
            val moved = Change.Moved(from = path, path = path)
            moved.hashCode() shouldBe Change.Moved(from = path, path = path).hashCode()
            Change.Deleted(path).toString() shouldContain "Deleted"
            Change.Overflow(path) shouldBe Change.Overflow(path)
            Change.Modified(path).equals(created) shouldBe false
        }
    }
})
