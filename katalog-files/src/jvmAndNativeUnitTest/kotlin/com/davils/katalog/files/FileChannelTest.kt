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

import com.davils.kore.core.size.bytes
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val FILE_NAME: String = "a.txt"
private const val CUT_SIZE: Long = 3
private const val RANGE: Long = 50
private const val FAR: Long = 100
private const val NEAR: Long = 10
private const val BEYOND: Long = 110
private val SHORT_WAIT = 30.milliseconds
private val POLL = 5.milliseconds

private suspend fun DiskFile.forUpdate(): FileChannel = open {
    read()
    write()
}

class FileChannelTest : FunSpec({
    onEveryBackend(
        configure = {
            locks {
                timeout = SHORT_WAIT
                pollInterval = POLL
            }
        },
    ) { disk ->
        context("reading and writing") {
            test("reads and writes at positions") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    file.forUpdate().use { opened ->
                        val tail = "TENT".encodeToByteArray()
                        opened.write(at = 3, from = tail) shouldBe tail.size
                        val target = ByteArray(CONTENT.length)
                        opened.read(at = 0, into = target) shouldBe CONTENT.length
                        target.decodeToString() shouldBe "conTENT"
                        opened.read(at = CONTENT.length.toLong(), into = target) shouldBe -1
                        opened.read(at = 0, into = target, offset = 0, length = 0) shouldBe 0
                        opened.size() shouldBe CONTENT.length.bytes
                        opened.info().isFile shouldBe true
                        opened.path shouldBe file.path
                    }
                }
            }

            test("appends whatever the position") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    file.open { append() }.use { channel ->
                        channel.write(at = 0, from = "!".encodeToByteArray())
                    }

                    file.readText() shouldBe "$CONTENT!"
                }
            }

            test("cuts, flushes and keeps a longer size") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    file.open { write() }.use { channel ->
                        channel.truncate(CUT_SIZE.bytes)
                        channel.truncate(FAR.bytes)
                        channel.sync()
                        channel.sync(metadata = false)
                        channel.size() shouldBe CUT_SIZE.bytes
                    }
                }
            }

            test("creates a new file with options and refuses a link in its place") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)
                    val created = file.open {
                        createNew()
                        ownerOnly()
                    }
                    created.close()
                    val truncated = file.open {
                        create()
                        truncate()
                    }
                    truncated.close()
                    directory.link("link").create(file.path)

                    shouldThrow<FileException> { directory.file("link").open { write() } }
                    failing(FileError.AlreadyExists) { directory.file("link").open { createNew() } }
                }
            }

            test("refuses ranges outside the array and negative sizes") {
                disk.scratch { directory ->
                    val reading = directory.written(FILE_NAME).open()
                    reading.use { channel ->
                        shouldThrow<IllegalArgumentException> { channel.read(at = -1, into = ByteArray(1)) }
                        shouldThrow<IllegalArgumentException> {
                            channel.write(at = 0, from = ByteArray(1), offset = 1, length = 1)
                        }
                        shouldThrow<IllegalArgumentException> { channel.tryLock(at = -1) }
                        shouldThrow<IllegalArgumentException> { channel.lock(timeout = Duration.ZERO) }
                    }
                }
            }

            test("fails every operation once closed") {
                disk.scratch { directory ->
                    val channel = directory.written(FILE_NAME).open()
                    channel.close()
                    channel.close()

                    channel.isOpen shouldBe false
                    failing(FileError.Closed) { channel.size() }
                    channel.toString() shouldStartWith "FileChannel("
                }
            }
        }

        context("locking") {
            test("refuses a second exclusive lock in the same process") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val first = file.forUpdate()
                    val second = file.forUpdate()
                    try {
                        val lock = first.lock()

                        lock.isValid shouldBe true
                        second.tryLock() shouldBe null
                        val failure = failing(FileError.Timeout) { second.lock() }
                        failure.operation shouldBe FileOperation.Lock
                        lock.release()
                        lock.release()
                        lock.isValid shouldBe false
                        second.tryLock().shouldNotBeNull()
                    } finally {
                        first.close()
                        second.close()
                    }
                }
            }

            test("lets shared locks and disjoint ranges coexist") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val first = file.forUpdate()
                    val second = file.forUpdate()
                    try {
                        first.lock(size = RANGE, shared = true).isShared shouldBe true
                        val isSharedInProcess = disk.capabilities.backend != FilesBackend.Jdk
                        (second.tryLock(size = RANGE, shared = true) != null) shouldBe isSharedInProcess
                        first.tryLock(at = FAR, size = NEAR).shouldNotBeNull()
                        val disjoint = second.tryLock(at = BEYOND, size = NEAR)
                        disjoint?.toString().orEmpty() shouldStartWith "FileLock("
                        disjoint?.position shouldBe BEYOND
                        disjoint?.size shouldBe NEAR
                    } finally {
                        first.close()
                        second.close()
                    }
                }
            }

            test("releases its locks when the channel closes") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val first = file.forUpdate()
                    val lock = first.lock()
                    first.close()

                    lock.isValid shouldBe false
                    file.forUpdate().use { second ->
                        second.tryLock().shouldNotBeNull()
                    }
                }
            }

            test("refuses an exclusive lock on a channel only for reading") {
                disk.scratch { directory ->
                    val reading = directory.written(FILE_NAME).open()
                    reading.use { channel ->
                        failing(FileError.AccessDenied) { channel.tryLock() }
                    }
                }
            }
        }

        context("running under a lock") {
            test("runs the block, creates a missing file and frees the lock afterwards") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)

                    file.withLock { CONTENT } shouldBe CONTENT
                    file.exists() shouldBe true
                    file.withLock(shared = true) { file.tryWithLock(shared = true) { true } }
                    file.tryWithLock { OTHER_CONTENT } shouldBe OTHER_CONTENT
                }
            }

            test("times out or gives up while another holder keeps the lock") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    file.withLock {
                        file.tryWithLock { true } shouldBe null
                        failing(FileError.Timeout) { file.withLock(timeout = SHORT_WAIT) { true } }
                    }
                    shouldThrow<IllegalArgumentException> { file.withLock(timeout = Duration.ZERO) { true } }
                }
            }
        }
    }
})
