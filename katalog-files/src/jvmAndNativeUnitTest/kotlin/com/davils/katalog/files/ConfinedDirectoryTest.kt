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
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.time.Instant

private const val FILE_NAME: String = "a.txt"
private const val LINK_NAME: String = "link"
private const val INNER_FILE: String = "sub/inner/a.txt"
private val EPOCH_TIME: Instant = Instant.fromEpochSeconds(1_600_000_000)

class ConfinedDirectoryTest : FunSpec({
    onEveryBackend { disk ->
        context("resolving names") {
            test("reads, lists and opens entries below the directory") {
                disk.scratch { directory ->
                    directory.directory("sub/inner").ensureExists()
                    directory.written(INNER_FILE)
                    directory.confined { root ->
                        root.file(INNER_FILE).exists() shouldBe true
                        root.file("sub/missing").exists() shouldBe false
                        val sub = root.directory("sub")
                        sub.info().isDirectory shouldBe true
                        root.info().isDirectory shouldBe true
                        root.list().map { entry -> entry.name } shouldContainExactly listOf("sub")
                        val inner = root.directory("./sub/inner").list()
                        inner.map { entry -> entry.name } shouldContainExactly listOf(FILE_NAME)
                        root.file(INNER_FILE).readText() shouldBe CONTENT
                        root.file(INNER_FILE).path shouldBe directory.file(INNER_FILE).path
                        val opened = root.file(INNER_FILE).open()
                        opened.use { channel ->
                            channel.size() shouldBe CONTENT.length.bytes
                        }
                    }
                }
            }

            test("refuses a parent name and an absolute path before reading") {
                disk.scratch { directory ->
                    directory.confined { root ->
                        failing(FileError.ConfinementBreach) { root.file("../x").info() }
                        failing(FileError.ConfinementBreach) { root.directory(directory.path.toString()).info() }
                    }
                }
            }

            test("never follows a link on the way or at the end").config(
                enabledIf = { disk.style == PathStyle.Posix },
            ) {
                disk.scratch { directory ->
                    val outside = directory.created("outside")
                    outside.written(FILE_NAME)
                    val root = directory.created("root")
                    root.link(LINK_NAME).create(outside.path)
                    root.confined { confined ->
                        val link = confined.link(LINK_NAME)
                        link.info().isLink shouldBe true
                        failing(FileError.LinkLoop) { confined.file("link/a.txt").info() }
                        failing(FileError.LinkLoop) { confined.file(LINK_NAME).open() }
                        failing(FileError.LinkLoop) { confined.directory(LINK_NAME).list() }
                        failing(FileError.LinkLoop) { confined.file(LINK_NAME).readText() }
                    }
                }
            }

            test("refuses to open a link as the directory").config(enabledIf = { disk.style == PathStyle.Posix }) {
                disk.scratch { directory ->
                    val target = directory.created("target")
                    directory.link(LINK_NAME).create(target.path)

                    failing(FileError.LinkLoop) { directory.directory(LINK_NAME).confined { true } }
                }
            }
        }

        context("changing entries") {
            test("creates, writes, moves and deletes below the directory") {
                disk.scratch { directory ->
                    directory.confined { root ->
                        val made = root.directory("d")
                        made.create()
                        made.file(FILE_NAME).write(CONTENT)
                        val moved = made.file(FILE_NAME).moveTo(made.file("b.txt"))

                        made.list().map { entry -> entry.name } shouldContainExactly listOf("b.txt")
                        made.path shouldBe directory.directory("d").path
                        moved.readText() shouldBe CONTENT
                        moved.delete()
                        made.delete()
                        root.list() shouldBe emptyList()
                    }
                }
            }

            test("refuses to move onto an existing entry unless replacing") {
                disk.scratch { directory ->
                    directory.written("a")
                    directory.written("b", text = OTHER_CONTENT)
                    directory.confined { root ->
                        failing(FileError.AlreadyExists) { root.file("a").moveTo(root.file("b")) }
                        root.file("a").moveTo(root.file("b")) { overwrite() }
                    }

                    directory.file("b").readText() shouldBe CONTENT
                }
            }

            test("creates and reads links and sets permissions and times") {
                disk.scratch { directory ->
                    directory.written(FILE_NAME)
                    directory.confined { root ->
                        val relative = FilePath.parse(FILE_NAME, disk.style)
                        root.link(LINK_NAME).create(relative)
                        root.link(LINK_NAME).target() shouldBe relative
                        root.file(FILE_NAME).setLastModified(EPOCH_TIME)
                        root.file(FILE_NAME).lastModified() shouldBe EPOCH_TIME
                        val outcome = attempt { root.file(FILE_NAME).setPermissions(permissions("rw-------")) }
                        val expected = FileError.Unsupported.takeIf { disk.style == PathStyle.Windows }
                        outcome.exceptionOrNull()?.error shouldBe expected
                    }
                }
            }

            test("fails every operation once its block returned") {
                disk.scratch { directory ->
                    val kept = directory.confined { root -> root }

                    failing(FileError.Closed) { kept.list() }
                    kept.toString() shouldBe directory.toString()
                }
            }
        }
    }
})
