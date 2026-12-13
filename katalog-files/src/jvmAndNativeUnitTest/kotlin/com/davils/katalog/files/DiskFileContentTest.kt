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

import com.davils.katalog.files.internal.disk.Alteration
import com.davils.katalog.files.internal.disk.altered
import com.davils.kore.core.size.DataSize
import com.davils.kore.core.size.bytes
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.toList
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.milliseconds

private const val SMALL_LIMIT: Int = 4
private const val PREFIX_TEXT: String = "cont"
private val MALFORMED: ByteArray = byteArrayOf(0xC3.toByte(), 0x28)
private const val UNPAIRED: String = "a\uD800b"
private const val STAGED_PREFIX: String = ".staged-"
private const val FILE_NAME: String = "a.txt"
private const val MISSING: String = "missing"
private const val DIFFERENCE_AT: Long = 3
private const val ANSWER: Int = 42
private const val DEFAULTS: String = "defaults"
private val SHORT_WAIT = 30.milliseconds
private val POLL = 5.milliseconds

private fun quickLocks(): DiskConfiguration {
    val builder = DiskBuilder(EmptyCoroutineContext)
    builder.locks {
        timeout = SHORT_WAIT
        pollInterval = POLL
    }
    return builder.build()
}

class DiskFileContentTest : FunSpec({
    onEveryBackend { disk ->
        context("reading and writing a whole file") {
            test("returns the bytes and the text that were written") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)
                    file.write(CONTENT.encodeToByteArray())

                    file.readBytes().decodeToString() shouldBe CONTENT
                    file.readText() shouldBe CONTENT
                    file.size() shouldBe CONTENT.length.bytes
                }
            }

            test("replaces an existing file with the new content") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME, text = "longer content")
                    file.write(OTHER_CONTENT)

                    file.readText() shouldBe OTHER_CONTENT
                }
            }

            test("refuses an existing file when asked to fail and keeps it when asked to keep") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    failing(FileError.AlreadyExists) { file.write(OTHER_CONTENT) { ifExists(Existing.Fail) } }
                    file.write(OTHER_CONTENT) { ifExists(Existing.Keep) }
                    file.readText() shouldBe CONTENT
                    directory.list().map { entry -> entry.name } shouldContainExactly listOf(FILE_NAME)
                }
            }

            test("writes only an absent file") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)

                    file.writeIfAbsent(CONTENT) shouldBe true
                    file.writeIfAbsent(OTHER_CONTENT) shouldBe false
                    file.writeIfAbsent(OTHER_CONTENT.encodeToByteArray()) shouldBe false
                    file.readText() shouldBe CONTENT
                    directory.file("b").writeIfAbsent(CONTENT.encodeToByteArray()) shouldBe true
                }
            }

            test("creates missing parents when asked") {
                disk.scratch { directory ->
                    val file = directory.file("a/b/c.txt")

                    failing(FileError.NotFound) { file.write(CONTENT) }
                    file.write(CONTENT) { createParents() }
                    file.readText() shouldBe CONTENT
                }
            }

            test("writes in place when asked to be fast") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME, text = "longer content")
                    file.write(OTHER_CONTENT) { fast() }

                    file.readText() shouldBe OTHER_CONTENT
                    failing(FileError.AlreadyExists) {
                        file.write(CONTENT) {
                            fast()
                            ifExists(Existing.Fail)
                        }
                    }
                    file.write(CONTENT) {
                        fast()
                        ifExists(Existing.Keep)
                    }
                    file.readText() shouldBe OTHER_CONTENT
                    directory.file("b").write(CONTENT) {
                        fast()
                        ownerOnly()
                    }
                }
            }

            test("splits lines at every kind of line break without an empty last line") {
                disk.scratch { directory ->
                    val text = listOf("a\r\n", "b\r", "c\n", "d\n").joinToString(separator = "")
                    val file = directory.written("lines.txt", text = text)

                    file.readLines() shouldContainExactly listOf("a", "b", "c", "d")
                    file.lines().toList() shouldContainExactly listOf("a", "b", "c", "d")
                }
            }

            test("writes lines with the line break of the system") {
                disk.scratch { directory ->
                    val file = directory.file("lines.txt")
                    file.writeLines(listOf("a", "b"))

                    file.readLines() shouldContainExactly listOf("a", "b")
                }
            }

            test("appends to the end and creates a missing file") {
                disk.scratch { directory ->
                    val file = directory.file("log.txt")
                    file.append("a")
                    file.append("b".encodeToByteArray())
                    file.appendLine("c")

                    file.readLines() shouldContainExactly listOf("abc")
                    failing(FileError.MalformedText) { file.append(UNPAIRED) }
                }
            }

            test("refuses a file beyond the read limit and reads one exactly at it") {
                val limited = disk.limited { maxReadSize = SMALL_LIMIT.bytes }
                limited.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val exact = directory.written("b", text = PREFIX_TEXT)

                    failing(FileError.LimitExceeded) { file.readBytes() }
                    exact.readText() shouldBe PREFIX_TEXT
                }
            }

            test("refuses content that is no UTF-8 and text with an unpaired surrogate") {
                disk.scratch { directory ->
                    val file = directory.file("a.bin")
                    file.write(MALFORMED)

                    failing(FileError.MalformedText) { file.readText() }
                    failing(FileError.MalformedText) { file.readLines() }
                    failing(FileError.MalformedText) { directory.file(FILE_NAME).write(UNPAIRED) }
                }
            }

            test("reports a missing file, or null and a fallback where asked") {
                disk.scratch { directory ->
                    val missing = directory.file(MISSING)

                    val failure = failing(FileError.NotFound) { missing.readText() }
                    failure.operation shouldBe FileOperation.Read
                    failure.path shouldBe missing.path
                    failing(FileError.NotFound) { missing.readBytes() }
                    missing.readTextOrNull() shouldBe null
                    missing.readBytesOrNull() shouldBe null
                    missing.readTextOr { DEFAULTS } shouldBe DEFAULTS
                    directory.written(FILE_NAME).readTextOr { DEFAULTS } shouldBe CONTENT
                    val present = directory.file(FILE_NAME).readBytesOrNull()
                    present?.decodeToString() shouldBe CONTENT
                }
            }
        }

        context("writing atomically") {
            test("leaves no staged file behind") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    file.write(OTHER_CONTENT)

                    directory.list().map { entry -> entry.name } shouldContainExactly listOf(FILE_NAME)
                }
            }

            test("creates a missing file accessible only to its owner when asked") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)
                    file.write(CONTENT) { ownerOnly() }

                    val expected = permissions("rw-------").takeIf { disk.capabilities.hasPosixAttributes }
                    file.info().permissions shouldBe expected
                }
            }

            test("keeps the permissions of a replaced file") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    if (disk.capabilities.hasPosixAttributes) file.setPermissions(permissions("rw-r-----"))
                    val before = file.info().permissions
                    file.write(OTHER_CONTENT)

                    file.info().permissions shouldBe before
                }
            }

            test("leaves the target and no staged file when the rename fails") {
                disk.scratch { directory ->
                    val taken = directory.created("taken")
                    taken.written("inside")

                    shouldThrow<FileException> { directory.file("taken").write(CONTENT) }
                    taken.info().isDirectory shouldBe true
                    directory.list().none { entry -> entry.name.startsWith(STAGED_PREFIX) } shouldBe true
                }
            }

            test("reports a missing directory") {
                disk.scratch { directory ->
                    failing(FileError.NotFound) { directory.file("missing/a.txt").write(CONTENT) }
                }
            }

            test("writes through a sink and removes the staged file when the content fails") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)
                    file.write { sink -> sink.writeInt(ANSWER) }
                    file.read { source -> source.readInt() } shouldBe ANSWER

                    shouldThrow<IllegalStateException> {
                        file.write { sink ->
                            sink.writeString(CONTENT)
                            error("stop")
                        }
                    }
                    file.read { source -> source.readInt() } shouldBe ANSWER
                    val listed = attempt { directory.list() }
                    listed.exceptionOrNull()?.systemCode shouldBe null
                    listed.getOrThrow().map { entry -> entry.name } shouldContainExactly listOf(FILE_NAME)
                }
            }

            test("reads through a source to its end") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    file.read { source -> source.readString() } shouldBe CONTENT
                    failing(FileError.NotFound) { directory.file(MISSING).read { source -> source.readString() } }
                }
            }
        }

        context("updating") {
            val isUpdating = disk.backend.isReplacingOpenFiles

            test("reads, changes and replaces the text").config(enabledIf = { isUpdating }) {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME, text = "a-a")

                    file.update { old -> old.replace(oldValue = "a", newValue = "b") } shouldBe "b-b"
                    file.readText() shouldBe "b-b"
                    directory.list().map { entry -> entry.name } shouldContainExactly listOf(FILE_NAME)
                }
            }

            test("times out while another holder keeps the lock").config(enabledIf = { isUpdating }) {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    file.withLock {
                        val quick = Disk(configuration = quickLocks(), backend = disk.backend).file(file.path)
                        val failure = failing(FileError.Timeout) { quick.update { old -> old + OTHER_CONTENT } }
                        failure.operation shouldBe FileOperation.Update
                    }
                    file.readText() shouldBe CONTENT
                }
            }

            test("reports a missing file and refuses text it cannot write").config(enabledIf = { isUpdating }) {
                disk.scratch { directory ->
                    failing(FileError.NotFound) { directory.file(MISSING).update { old -> old } }
                    val file = directory.written(FILE_NAME)
                    failing(FileError.MalformedText) { file.update { UNPAIRED } }
                    file.readText() shouldBe CONTENT
                }
            }

            test("refuses an update where the backend cannot replace a file it holds open") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val holding = disk.altered(Alteration(isReplacingOpenFiles = false)).file(file.path)

                    val failure = failing(FileError.Unsupported) { holding.update { old -> old + OTHER_CONTENT } }

                    failure.operation shouldBe FileOperation.Update
                    file.readText() shouldBe CONTENT
                }
            }
        }

        context("touching") {
            test("creates a missing file empty and keeps the content of an existing one") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)
                    file.touch()
                    file.size() shouldBe DataSize.ZERO

                    val existing = directory.written("b")
                    existing.touch()
                    existing.readText() shouldBe CONTENT
                }
            }
        }

        context("comparing files") {
            test("finds no difference in equal files or in one file") {
                disk.scratch { directory ->
                    val first = directory.written("a")
                    val second = directory.written("b")

                    first.firstDifference(second) shouldBe null
                    first.firstDifference(first) shouldBe null
                    first.contentEquals(second) shouldBe true
                }
            }

            test("finds the first different byte and the end of a prefix") {
                disk.scratch { directory ->
                    val first = directory.written("a")
                    val second = directory.written("b", text = "conTent")
                    val prefix = directory.written("c", text = PREFIX_TEXT)

                    first.firstDifference(second) shouldBe DIFFERENCE_AT
                    first.firstDifference(prefix) shouldBe PREFIX_TEXT.length.toLong()
                    prefix.firstDifference(first) shouldBe PREFIX_TEXT.length.toLong()
                    first.contentEquals(second) shouldBe false
                }
            }

            test("compares files longer than one buffer") {
                disk.scratch { directory ->
                    val bytes = ByteArray(DiskLimits.COPY_BUFFER_SIZE * 2 + 1) { index -> index.toByte() }
                    val changed = bytes.copyOf().also { copy -> copy[DiskLimits.COPY_BUFFER_SIZE + 1] = 0 }
                    val first = directory.file("a")
                    first.write(bytes)
                    val second = directory.file("b")
                    second.write(bytes)
                    val third = directory.file("c")
                    third.write(changed)

                    first.firstDifference(second) shouldBe null
                    first.firstDifference(third) shouldBe DiskLimits.COPY_BUFFER_SIZE + 1L
                }
            }

            test("reports a missing file") {
                disk.scratch { directory ->
                    val first = directory.written("a")

                    failing(FileError.NotFound) { first.firstDifference(directory.file(MISSING)) }
                }
            }
        }
    }
})
