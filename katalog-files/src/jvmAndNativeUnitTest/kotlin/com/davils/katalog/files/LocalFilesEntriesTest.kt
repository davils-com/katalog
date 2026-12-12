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

private const val FILE_NAME: String = "a.txt"
private const val COPY_NAME: String = "b.txt"
private const val LINK_NAME: String = "link"
private const val TREE_ENTRIES: Int = 5
private const val AS_FILE: String = "as-file"

class LocalFilesEntriesTest : FunSpec({
    onEveryBackend { files ->
        context("creating") {
            test("creates a file once and refuses it the second time") {
                files.scratch { directory ->
                    val path = directory.resolve(FILE_NAME)
                    createFile(path).getOrThrow()

                    size(path).getOrThrow() shouldBe 0L
                    createFile(path) shouldFailWith FileError.AlreadyExists
                }
            }

            test("creates a file and a directory with the given permissions") {
                files.scratch { directory ->
                    val permissions = setOf(
                        PosixPermission.OwnerRead,
                        PosixPermission.OwnerWrite,
                    ).takeIf { style == PathStyle.Posix }
                    createFile(directory.resolve(FILE_NAME), permissions).getOrThrow()
                    createDirectory(
                        directory.resolve("d"),
                        permissions?.plus(PosixPermission.OwnerExecute),
                    ).getOrThrow()

                    attributes(directory.resolve(FILE_NAME)).getOrThrow().permissions shouldBe permissions
                }
            }

            test("creates a directory whose parent exists only") {
                files.scratch { directory ->
                    createDirectory(directory.resolve("d")).getOrThrow()

                    isDirectory(directory.resolve("d")).getOrThrow() shouldBe true
                    createDirectory(directory.resolve("d")) shouldFailWith FileError.AlreadyExists
                    createDirectory(directory.resolve("x/y")) shouldFailWith FileError.NotFound
                }
            }

            test("creates missing parents and accepts an existing directory") {
                files.scratch { directory ->
                    val nested = directory.resolve("a/b/c")
                    createDirectories(nested).getOrThrow()
                    createDirectories(nested).getOrThrow()

                    isDirectory(nested).getOrThrow() shouldBe true
                }
            }

            test("refuses parents when an entry on the way is a file") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))

                    createDirectories(path.resolve("d")).errorOrNull() shouldBe FileError.NotDirectory
                    createDirectories(path) shouldFailWith FileError.NotDirectory
                }
            }

            test("creates a symbolic link that is read back as written") {
                files.scratch { directory ->
                    val target = file(directory.resolve(FILE_NAME))
                    val link = directory.resolve(LINK_NAME)
                    createSymbolicLink(link, target).getOrThrow()

                    readSymbolicLink(link).getOrThrow() shouldBe target
                    isSymbolicLink(link).getOrThrow() shouldBe true
                    readText(link).getOrThrow() shouldBe CONTENT
                    readSymbolicLink(target) shouldFailWith FileError.NotLink
                }
            }

            test("creates a hard link to the same file") {
                files.scratch { directory ->
                    val target = file(directory.resolve(FILE_NAME))
                    val link = directory.resolve(COPY_NAME)
                    createLink(link, target).getOrThrow()

                    isSameFile(first = link, second = target).getOrThrow() shouldBe true
                    createLink(link, target) shouldFailWith FileError.AlreadyExists
                }
            }
        }

        context("deleting") {
            test("deletes a file, a link and an empty directory") {
                files.scratch { directory ->
                    val target = file(directory.resolve(FILE_NAME))
                    val link = directory.resolve(LINK_NAME)
                    createSymbolicLink(link, target).getOrThrow()
                    val empty = directory(directory.resolve("d"))

                    delete(link).getOrThrow()
                    delete(empty).getOrThrow()

                    exists(target).getOrThrow() shouldBe true
                    list(directory).getOrThrow() shouldContainExactly listOf(target)
                }
            }

            test("refuses a directory with entries and a missing entry") {
                files.scratch { directory ->
                    val full = directory(directory.resolve("d"))
                    file(full.resolve(FILE_NAME))

                    delete(full) shouldFailWith FileError.NotEmpty
                    delete(directory.resolve("missing")) shouldFailWith FileError.NotFound
                }
            }

            test("tells whether an entry was deleted") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))

                    deleteIfExists(path).getOrThrow() shouldBe true
                    deleteIfExists(path).getOrThrow() shouldBe false
                }
            }

            test("deletes a tree and counts its entries without following a link") {
                files.scratch { directory ->
                    val outside = directory(directory.resolve("outside"))
                    val kept = file(outside.resolve(FILE_NAME))
                    val tree = directory(directory.resolve("tree"))
                    directory(tree.resolve("a"))
                    file(tree.resolve("a/b.txt"))
                    file(tree.resolve("c.txt"))
                    createSymbolicLink(link = tree.resolve(LINK_NAME), target = outside).getOrThrow()

                    deleteRecursively(tree).getOrThrow() shouldBe TREE_ENTRIES
                    exists(tree).getOrThrow() shouldBe false
                    exists(kept).getOrThrow() shouldBe true
                }
            }

            test("deletes a lone file and nothing for a missing path") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))

                    deleteRecursively(path).getOrThrow() shouldBe 1
                    deleteRecursively(path).getOrThrow() shouldBe 0
                }
            }

            test("stops a tree beyond the walk limits") {
                val shallow = files { maxWalkDepth = 1 }
                shallow.scratch { directory ->
                    createDirectories(directory.resolve("a/b/c")).getOrThrow()

                    deleteRecursively(directory.resolve("a")) shouldFailWith FileError.LimitExceeded
                }
                val small = files { maxWalkEntries = 1 }
                small.scratch { directory ->
                    createDirectory(directory.resolve("a")).getOrThrow()
                    file(directory.resolve("a/x"))
                    file(directory.resolve("a/y"))

                    deleteRecursively(directory.resolve("a")) shouldFailWith FileError.LimitExceeded
                }
                val narrow = files { maxListEntries = 1 }
                narrow.scratch { directory ->
                    createDirectory(directory.resolve("a")).getOrThrow()
                    file(directory.resolve("a/x"))
                    file(directory.resolve("a/y"))

                    deleteRecursively(directory.resolve("a")) shouldFailWith FileError.LimitExceeded
                }
            }
        }

        context("copying") {
            test("copies the content and refuses an existing target") {
                files.scratch { directory ->
                    val source = file(directory.resolve(FILE_NAME))
                    val target = directory.resolve(COPY_NAME)
                    copy(source, target).getOrThrow()

                    readText(target).getOrThrow() shouldBe CONTENT
                    copy(source, target) shouldFailWith FileError.AlreadyExists
                }
            }

            test("replaces an existing target and keeps the attributes") {
                files.scratch { directory ->
                    val source = file(directory.resolve(FILE_NAME))
                    val target = file(directory.resolve(COPY_NAME), text = OTHER_CONTENT)
                    copy(source, target, setOf(CopyOption.ReplaceExisting, CopyOption.CopyAttributes)).getOrThrow()

                    readText(target).getOrThrow() shouldBe CONTENT
                    attributes(target).getOrThrow().lastModified shouldBe attributes(source).getOrThrow().lastModified
                    attributes(target).getOrThrow().permissions shouldBe attributes(source).getOrThrow().permissions
                }
            }

            test("copies a link as a link or as what it points to") {
                files.scratch { directory ->
                    val source = file(directory.resolve(FILE_NAME))
                    val link = directory.resolve(LINK_NAME)
                    createSymbolicLink(link, source).getOrThrow()
                    val options = setOf(CopyOption.NoFollowLinks)
                    copy(source = link, target = directory.resolve("as-link"), options = options).getOrThrow()
                    copy(source = link, target = directory.resolve(AS_FILE)).getOrThrow()

                    isSymbolicLink(directory.resolve("as-link")).getOrThrow() shouldBe true
                    isSymbolicLink(directory.resolve(AS_FILE)).getOrThrow() shouldBe false
                    readText(directory.resolve(AS_FILE)).getOrThrow() shouldBe CONTENT
                }
            }

            test("copies a directory without its entries") {
                files.scratch { directory ->
                    val source = directory(directory.resolve("d"))
                    file(source.resolve(FILE_NAME))
                    copy(source, directory.resolve("e"), setOf(CopyOption.CopyAttributes)).getOrThrow()

                    list(directory.resolve("e")).getOrThrow() shouldBe emptyList()
                }
            }

            test("copies content longer than one buffer") {
                files.scratch { directory ->
                    val bytes = ByteArray(FilesLimits.COPY_BUFFER_SIZE * 2 + 3) { index -> index.toByte() }
                    writeBytes(directory.resolve(FILE_NAME), bytes).getOrThrow()
                    copy(source = directory.resolve(FILE_NAME), target = directory.resolve(COPY_NAME)).getOrThrow()

                    val difference = mismatch(
                        first = directory.resolve(FILE_NAME),
                        second = directory.resolve(COPY_NAME),
                    )
                    difference.getOrThrow() shouldBe -1L
                }
            }

            test("reports a missing source") {
                files.scratch { directory ->
                    val missing = directory.resolve("missing")
                    copy(source = missing, target = directory.resolve(COPY_NAME)) shouldFailWith FileError.NotFound
                }
            }
        }

        context("moving") {
            test("renames and refuses an existing target") {
                files.scratch { directory ->
                    val source = file(directory.resolve(FILE_NAME))
                    val target = directory.resolve(COPY_NAME)
                    move(source, target).getOrThrow()

                    exists(source).getOrThrow() shouldBe false
                    readText(target).getOrThrow() shouldBe CONTENT
                    file(source)
                    move(source, target) shouldFailWith FileError.AlreadyExists
                }
            }

            test("replaces an existing target, also atomically") {
                files.scratch { directory ->
                    val source = file(directory.resolve(FILE_NAME))
                    val target = file(directory.resolve(COPY_NAME), text = OTHER_CONTENT)
                    move(source, target, setOf(MoveOption.ReplaceExisting, MoveOption.AtomicMove)).getOrThrow()

                    readText(target).getOrThrow() shouldBe CONTENT
                }
            }

            test("moves a directory with its entries") {
                files.scratch { directory ->
                    val source = directory(directory.resolve("d"))
                    file(source.resolve(FILE_NAME))
                    move(source, directory.resolve("e")).getOrThrow()

                    readText(directory.resolve("e").resolve(FILE_NAME)).getOrThrow() shouldBe CONTENT
                }
            }
        }

        context("listing") {
            test("returns the entries sorted by name") {
                files.scratch { directory ->
                    file(directory.resolve("b"))
                    file(directory.resolve("a"))
                    directory(directory.resolve("c"))

                    list(directory).getOrThrow() shouldContainExactly listOf("a", "b", "c").map(directory::resolve)
                }
            }

            test("refuses a directory beyond the list limit and a file") {
                val narrow = files { maxListEntries = 1 }
                narrow.scratch { directory ->
                    file(directory.resolve("a"))
                    file(directory.resolve("b"))

                    list(directory) shouldFailWith FileError.LimitExceeded
                    list(directory.resolve("a")) shouldFailWith FileError.NotDirectory
                }
            }
        }

        context("paths that do not belong to the disk") {
            test("are refused before the disk is read") {
                val other = when (files.style) {
                    PathStyle.Posix -> FilePath.parse("C:\\a", PathStyle.Windows)
                    PathStyle.Windows -> FilePath.parse("/a", PathStyle.Posix)
                }

                files.exists(other) shouldFailWith FileError.InvalidPath
                files.absolutePath(other) shouldFailWith FileError.InvalidPath
            }
        }
    }
})
