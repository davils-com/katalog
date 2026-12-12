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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldStartWith
import kotlin.time.Duration.Companion.milliseconds

private const val FILE_NAME: String = "a.txt"
private const val CUT_SIZE: Long = 3
private val SHORT_WAIT = 30.milliseconds
private val POLL = 5.milliseconds

class FileChannelTest : FunSpec({
    onEveryBackend(
        configure = {
            lockTimeout = SHORT_WAIT
            lockPollInterval = POLL
        },
    ) { files ->
        context("reading and writing") {
            test("reads and writes at positions") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val channel = open(path, setOf(OpenOption.Read, OpenOption.Write)).getOrThrow()
                    channel.use { opened ->
                        val tail = "TENT".encodeToByteArray()
                        opened.write(position = 3, source = tail).getOrThrow() shouldBe tail.size
                        val target = ByteArray(CONTENT.length)
                        opened.read(position = 0, target = target).getOrThrow() shouldBe CONTENT.length
                        target.decodeToString() shouldBe "conTENT"
                        opened.read(position = CONTENT.length.toLong(), target = target).getOrThrow() shouldBe -1
                        opened.read(position = 0, target = target, offset = 0, length = 0).getOrThrow() shouldBe 0
                        opened.size().getOrThrow() shouldBe CONTENT.length.toLong()
                        opened.attributes().getOrThrow().isRegularFile shouldBe true
                    }
                }
            }

            test("appends whatever the position") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val appending = open(path, setOf(OpenOption.Append)).getOrThrow()
                    appending.use { channel ->
                        channel.write(position = 0, source = "!".encodeToByteArray()).getOrThrow()
                    }

                    readText(path).getOrThrow() shouldBe "$CONTENT!"
                }
            }

            test("cuts, flushes and keeps a longer size") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val writing = open(path, setOf(OpenOption.Write)).getOrThrow()
                    writing.use { channel ->
                        channel.truncate(size = CUT_SIZE).getOrThrow()
                        channel.truncate(size = 100).getOrThrow()
                        channel.force().getOrThrow()
                        channel.force(isMetadata = false).getOrThrow()
                        channel.size().getOrThrow() shouldBe CUT_SIZE
                    }
                }
            }

            test("creates a new file with options and refuses a link in its place") {
                files.scratch { directory ->
                    val path = directory.resolve(FILE_NAME)
                    val options = setOf(OpenOption.Write, OpenOption.CreateNew, OpenOption.Sync, OpenOption.DataSync)
                    val created = open(path, options).getOrThrow()
                    created.close()
                    val link = directory.resolve("link")
                    createSymbolicLink(link, path).getOrThrow()

                    (open(link, setOf(OpenOption.Read, OpenOption.NoFollowLinks)) is FilesResult.Failure) shouldBe true
                    open(link, setOf(OpenOption.Write, OpenOption.CreateNew)) shouldFailWith FileError.AlreadyExists
                }
            }

            test("refuses ranges outside the array and negative sizes") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val reading = open(path).getOrThrow()
                    reading.use { channel ->
                        shouldThrow<IllegalArgumentException> { channel.read(position = -1, target = ByteArray(1)) }
                        shouldThrow<IllegalArgumentException> {
                            channel.write(
                                position = 0,
                                source = ByteArray(1),
                                offset = 1,
                                length = 1,
                            )
                        }
                        shouldThrow<IllegalArgumentException> { channel.truncate(size = -1) }
                        shouldThrow<IllegalArgumentException> { channel.tryLock(position = -1) }
                    }
                }
            }

            test("fails every operation once closed") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val channel = open(path).getOrThrow()
                    channel.close()
                    channel.close()

                    channel.isOpen shouldBe false
                    channel.size() shouldFailWith FileError.Closed
                    channel.toString() shouldStartWith "FileChannel("
                }
            }
        }

        context("locking") {
            test("refuses a second exclusive lock in the same process") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val first = open(path, setOf(OpenOption.Read, OpenOption.Write)).getOrThrow()
                    val second = open(path, setOf(OpenOption.Read, OpenOption.Write)).getOrThrow()
                    try {
                        val lock = first.lock().getOrThrow()

                        lock.isValid shouldBe true
                        second.tryLock().getOrThrow() shouldBe null
                        second.lock() shouldFailWith FileError.Timeout
                        lock.release().getOrThrow()
                        lock.release().getOrThrow()
                        lock.isValid shouldBe false
                        second.tryLock().getOrThrow() shouldNotBe null
                    } finally {
                        first.close()
                        second.close()
                    }
                }
            }

            test("lets shared locks and disjoint ranges coexist") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val first = open(path, setOf(OpenOption.Read, OpenOption.Write)).getOrThrow()
                    val second = open(path, setOf(OpenOption.Read, OpenOption.Write)).getOrThrow()
                    try {
                        first.lock(size = 50, isShared = true).getOrThrow().isShared shouldBe true
                        val isSharedInProcess = capabilities.backend != FilesBackend.Jdk
                        (second.tryLock(size = 50, isShared = true).getOrThrow() != null) shouldBe isSharedInProcess
                        first.tryLock(position = 100, size = 10).getOrThrow() shouldNotBe null
                        val disjoint = second.tryLock(position = 110, size = 10).getOrThrow()
                        disjoint?.toString().orEmpty() shouldStartWith "FileLock("
                    } finally {
                        first.close()
                        second.close()
                    }
                }
            }

            test("releases its locks when the channel closes") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val first = open(path, setOf(OpenOption.Read, OpenOption.Write)).getOrThrow()
                    val lock = first.lock().getOrThrow()
                    first.close()

                    lock.isValid shouldBe false
                    val reopened = open(path, setOf(OpenOption.Read, OpenOption.Write)).getOrThrow()
                    reopened.use { second ->
                        second.tryLock().getOrThrow() shouldNotBe null
                    }
                }
            }

            test("refuses an exclusive lock on a channel only for reading") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val reading = open(path).getOrThrow()
                    reading.use { channel ->
                        channel.tryLock() shouldFailWith FileError.AccessDenied
                    }
                }
            }
        }
    }
})
