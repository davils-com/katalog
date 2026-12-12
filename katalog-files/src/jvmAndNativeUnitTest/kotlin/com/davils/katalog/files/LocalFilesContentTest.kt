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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val SMALL_LIMIT: Int = 4
private const val PREFIX_TEXT: String = "cont"
private val MALFORMED: ByteArray = byteArrayOf(0xC3.toByte(), 0x28)
private const val UNPAIRED: String = "a\uD800b"
private const val STAGED_PREFIX: String = ".staged-"
private const val FILE_NAME: String = "a.txt"
private const val MISSING: String = "missing"
private const val DIFFERENCE_AT: Long = 3

class LocalFilesContentTest : FunSpec({
    onEveryBackend { files ->
        context("reading and writing a whole file") {
            test("returns the bytes and the text that were written") {
                files.scratch { directory ->
                    val path = directory.resolve(FILE_NAME)
                    writeBytes(path, CONTENT.encodeToByteArray()).getOrThrow()

                    val bytes = readBytes(path).getOrThrow()
                    bytes.decodeToString() shouldBe CONTENT
                    readText(path).getOrThrow() shouldBe CONTENT
                }
            }

            test("cuts an existing file to the new content") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME), text = "longer content")
                    writeText(path, OTHER_CONTENT).getOrThrow()

                    readText(path).getOrThrow() shouldBe OTHER_CONTENT
                }
            }

            test("refuses to create a file that exists when asked for a new one") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))

                    writeText(
                        path,
                        OTHER_CONTENT,
                        options = setOf(OpenOption.CreateNew),
                    ) shouldFailWith FileError.AlreadyExists
                }
            }

            test("splits lines at every kind of line break without an empty last line") {
                files.scratch { directory ->
                    val text = listOf("a\r\n", "b\r", "c\n", "d\n").joinToString(separator = "")
                    val path = file(directory.resolve("lines.txt"), text = text)

                    readLines(path).getOrThrow() shouldContainExactly listOf("a", "b", "c", "d")
                }
            }

            test("writes lines with the line break of the system") {
                files.scratch { directory ->
                    val path = directory.resolve("lines.txt")
                    writeLines(path, listOf("a", "b")).getOrThrow()

                    readLines(path).getOrThrow() shouldContainExactly listOf("a", "b")
                }
            }

            test("appends to the end and creates a missing file") {
                files.scratch { directory ->
                    val path = directory.resolve("log.txt")
                    appendText(path, "a").getOrThrow()
                    appendBytes(path, "b".encodeToByteArray()).getOrThrow()

                    readText(path).getOrThrow() shouldBe "ab"
                }
            }

            test("refuses a file beyond the read limit") {
                val limited = files { maxReadSize = SMALL_LIMIT }
                limited.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))

                    readBytes(path) shouldFailWith FileError.LimitExceeded
                }
            }

            test("reads a file exactly at the read limit") {
                val limited = files { maxReadSize = SMALL_LIMIT }
                limited.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME), text = PREFIX_TEXT)

                    readText(path).getOrThrow() shouldBe PREFIX_TEXT
                }
            }

            test("refuses content that is no UTF-8") {
                files.scratch { directory ->
                    val path = directory.resolve("a.bin")
                    writeBytes(path, MALFORMED).getOrThrow()

                    readText(path) shouldFailWith FileError.MalformedText
                    readLines(path) shouldFailWith FileError.MalformedText
                }
            }

            test("refuses text with an unpaired surrogate") {
                files.scratch { directory ->
                    writeText(directory.resolve(FILE_NAME), UNPAIRED) shouldFailWith FileError.MalformedText
                }
            }

            test("reports a missing file") {
                files.scratch { directory ->
                    readBytes(directory.resolve(MISSING)) shouldFailWith FileError.NotFound
                    readText(directory.resolve(MISSING)) shouldFailWith FileError.NotFound
                }
            }
        }

        context("writing atomically") {
            test("replaces the content and leaves no staged file behind") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    writeAtomically(path, OTHER_CONTENT.encodeToByteArray()).getOrThrow()

                    readText(path).getOrThrow() shouldBe OTHER_CONTENT
                    list(directory).getOrThrow() shouldContainExactly listOf(path)
                }
            }

            test("creates a missing file with the given permissions without a flush") {
                files.scratch { directory ->
                    val path = directory.resolve(FILE_NAME)
                    val permissions = PosixPermission.OWNER_ONLY_FILE.takeIf { style == PathStyle.Posix }
                    writeAtomically(
                        path = path,
                        bytes = CONTENT.encodeToByteArray(),
                        permissions = permissions,
                        isDurable = false,
                    ).getOrThrow()

                    readText(path).getOrThrow() shouldBe CONTENT
                    attributes(path).getOrThrow().permissions shouldBe permissions
                }
            }

            test("leaves the target and no staged file when the rename fails") {
                files.scratch { directory ->
                    val path = directory(directory.resolve("taken"))
                    file(path.resolve("inside"))

                    (writeAtomically(path, CONTENT.encodeToByteArray()) is FilesResult.Failure) shouldBe true
                    isDirectory(path).getOrThrow() shouldBe true
                    val entries = list(directory).getOrThrow()
                    val names = entries.mapNotNull { found -> found.name }
                    names.none { name -> name.startsWith(STAGED_PREFIX) } shouldBe true
                }
            }

            test("reports a missing directory") {
                files.scratch { directory ->
                    writeAtomically(
                        directory.resolve("missing/a.txt"),
                        CONTENT.encodeToByteArray(),
                    ) shouldFailWith FileError.NotFound
                }
            }
        }

        context("comparing files") {
            test("finds no mismatch in equal files or in one path") {
                files.scratch { directory ->
                    val first = file(directory.resolve("a"))
                    val second = file(directory.resolve("b"))

                    mismatch(first, second).getOrThrow() shouldBe -1L
                    mismatch(first, first).getOrThrow() shouldBe -1L
                }
            }

            test("finds the first different byte and the end of a prefix") {
                files.scratch { directory ->
                    val first = file(directory.resolve("a"))
                    val second = file(directory.resolve("b"), text = "conTent")
                    val prefix = file(directory.resolve("c"), text = PREFIX_TEXT)

                    mismatch(first, second).getOrThrow() shouldBe DIFFERENCE_AT
                    mismatch(first, prefix).getOrThrow() shouldBe PREFIX_TEXT.length.toLong()
                    mismatch(first = prefix, second = first).getOrThrow() shouldBe PREFIX_TEXT.length.toLong()
                }
            }

            test("compares files longer than one buffer") {
                files.scratch { directory ->
                    val bytes = ByteArray(FilesLimits.COPY_BUFFER_SIZE * 2 + 1) { index -> index.toByte() }
                    val changed = bytes.copyOf().also { copy -> copy[FilesLimits.COPY_BUFFER_SIZE + 1] = 0 }
                    writeBytes(directory.resolve("a"), bytes).getOrThrow()
                    writeBytes(directory.resolve("b"), bytes).getOrThrow()
                    writeBytes(directory.resolve("c"), changed).getOrThrow()

                    mismatch(first = directory.resolve("a"), second = directory.resolve("b")).getOrThrow() shouldBe -1L
                    mismatch(
                        first = directory.resolve("a"),
                        second = directory.resolve("c"),
                    ).getOrThrow() shouldBe FilesLimits.COPY_BUFFER_SIZE + 1L
                }
            }

            test("reports a missing file") {
                files.scratch { directory ->
                    val first = file(directory.resolve("a"))

                    mismatch(first, directory.resolve(MISSING)) shouldFailWith FileError.NotFound
                }
            }
        }
    }
})
