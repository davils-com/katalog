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
import io.kotest.matchers.string.shouldStartWith
import kotlin.time.Instant

private const val FILE_NAME: String = "a.txt"
private const val LINK_NAME: String = "link"
private const val INNER_FILE: String = "sub/inner/a.txt"
private val EPOCH_TIME: Instant = Instant.fromEpochSeconds(1_600_000_000)

class SecureDirectoryTest : FunSpec({
    onEveryBackend { files ->
        fun relative(text: String): FilePath = FilePath.parse(text, files.style)

        context("resolving names") {
            test("reads, lists and opens entries below the directory") {
                files.scratch { directory ->
                    createDirectories(directory.resolve("sub/inner")).getOrThrow()
                    file(directory.resolve(INNER_FILE))
                    val opened = openSecureDirectory(directory).getOrThrow()
                    opened.use { secure ->
                        secure.exists(relative(INNER_FILE)).getOrThrow() shouldBe true
                        secure.exists(relative("sub/missing")).getOrThrow() shouldBe false
                        secure.attributes(relative("sub")).getOrThrow().isDirectory shouldBe true
                        secure.attributes(relative("")).getOrThrow().isDirectory shouldBe true
                        secure.list().getOrThrow() shouldContainExactly listOf("sub")
                        secure.list(relative("./sub/inner")).getOrThrow() shouldContainExactly listOf(FILE_NAME)
                        val readable = secure.open(relative(INNER_FILE)).getOrThrow()
                        readable.use { channel ->
                            channel.size().getOrThrow() shouldBe CONTENT.length.toLong()
                        }
                    }
                }
            }

            test("refuses a parent name and an absolute path before reading") {
                files.scratch { directory ->
                    val opened = openSecureDirectory(directory).getOrThrow()
                    opened.use { secure ->
                        secure.attributes(relative("../x")) shouldFailWith FileError.ConfinementBreach
                        secure.attributes(directory) shouldFailWith FileError.ConfinementBreach
                        secure.openDirectory(relative("")) shouldFailWith FileError.InvalidPath
                    }
                }
            }

            test(
                "never follows a link on the way or at the end",
            ).config(enabledIf = { files.style == PathStyle.Posix }) {
                files.scratch { directory ->
                    val outside = directory(directory.resolve("outside"))
                    file(outside.resolve(FILE_NAME))
                    val root = directory(directory.resolve("root"))
                    createSymbolicLink(link = root.resolve(LINK_NAME), target = outside).getOrThrow()
                    val opened = openSecureDirectory(root).getOrThrow()
                    opened.use { secure ->
                        secure.attributes(relative(LINK_NAME)).getOrThrow().isSymbolicLink shouldBe true
                        secure.attributes(relative("link/a.txt")) shouldFailWith FileError.LinkLoop
                        secure.open(relative(LINK_NAME)) shouldFailWith FileError.LinkLoop
                        secure.list(relative(LINK_NAME)) shouldFailWith FileError.LinkLoop
                    }
                }
            }

            test("refuses to open a link as the directory").config(enabledIf = { files.style == PathStyle.Posix }) {
                files.scratch { directory ->
                    val target = directory(directory.resolve("target"))
                    createSymbolicLink(directory.resolve(LINK_NAME), target).getOrThrow()

                    openSecureDirectory(directory.resolve(LINK_NAME)) shouldFailWith FileError.LinkLoop
                }
            }
        }

        context("changing entries") {
            test("creates, writes, moves and deletes below the directory") {
                files.scratch { directory ->
                    val opened = openSecureDirectory(directory).getOrThrow()
                    opened.use { secure ->
                        secure.createDirectory(relative("d")).getOrThrow()
                        val created = secure.open(relative("d/a.txt"), setOf(OpenOption.Write, OpenOption.CreateNew))
                        created.getOrThrow().use { channel ->
                            channel.write(position = 0, source = CONTENT.encodeToByteArray()).getOrThrow()
                        }
                        val child = secure.openDirectory(relative("d")).getOrThrow()
                        child.use { inner ->
                            secure.move(relative("d/a.txt"), inner, relative("b.txt")).getOrThrow()
                            inner.list().getOrThrow() shouldContainExactly listOf("b.txt")
                            inner.path shouldBe directory.resolve("d")
                        }
                        secure.delete(relative("d/b.txt")).getOrThrow()
                        secure.delete(relative("d")).getOrThrow()
                        secure.list().getOrThrow() shouldBe emptyList()
                    }
                }
            }

            test("refuses to move onto an existing entry unless replacing") {
                files.scratch { directory ->
                    file(directory.resolve("a"))
                    file(directory.resolve("b"), text = OTHER_CONTENT)
                    val opened = openSecureDirectory(directory).getOrThrow()
                    opened.use { secure ->
                        secure.move(relative("a"), secure, relative("b")) shouldFailWith FileError.AlreadyExists
                        val replaced = secure.move(
                            relative = relative("a"),
                            target = secure,
                            targetRelative = relative("b"),
                            isReplacing = true,
                        )
                        replaced.getOrThrow()
                    }

                    readText(directory.resolve("b")).getOrThrow() shouldBe CONTENT
                }
            }

            test("creates and reads links, sets permissions and times and flushes") {
                files.scratch { directory ->
                    file(directory.resolve(FILE_NAME))
                    val opened = openSecureDirectory(directory).getOrThrow()
                    opened.use { secure ->
                        val linked = secure.createSymbolicLink(
                            relative = relative(LINK_NAME),
                            target = relative(FILE_NAME),
                        )
                        linked.getOrThrow()
                        secure.readSymbolicLink(relative(LINK_NAME)).getOrThrow() shouldBe relative(FILE_NAME)
                        secure.setTimes(relative(FILE_NAME), lastModified = EPOCH_TIME).getOrThrow()
                        secure.attributes(relative(FILE_NAME)).getOrThrow().lastModified shouldBe EPOCH_TIME
                        val permissions = secure.setPermissions(relative(FILE_NAME), PosixPermission.OWNER_ONLY_FILE)
                        permissions.errorOrNull() shouldBe FileError.Unsupported.takeIf { style == PathStyle.Windows }
                        secure.sync().errorOrNull() shouldBe FileError.Unsupported.takeIf { style == PathStyle.Windows }
                    }
                }
            }

            test("fails every operation once closed") {
                files.scratch { directory ->
                    val secure = openSecureDirectory(directory).getOrThrow()
                    secure.close()
                    secure.close()

                    secure.isOpen shouldBe false
                    secure.list() shouldFailWith FileError.Closed
                    secure.toString() shouldStartWith "SecureDirectory("
                }
            }
        }
    }
})
