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

import com.davils.kore.core.size.DataSize
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val FILE_NAME: String = "a.txt"
private const val COPY_NAME: String = "b.txt"
private const val LINK_NAME: String = "link"
private const val TREE_ENTRIES: Int = 5
private const val AS_FILE: String = "as-file"
private const val MISSING: String = "missing"
private const val CLEARED: Int = 3

class DiskEntriesTest : FunSpec({
    onEveryBackend { disk ->
        context("creating") {
            test("creates a file empty with touch and a directory once") {
                disk.scratch { directory ->
                    val file = directory.file(FILE_NAME)
                    file.touch()
                    val made = directory.directory("d")
                    made.create()

                    file.size() shouldBe DataSize.ZERO
                    made.info().isDirectory shouldBe true
                    failing(FileError.AlreadyExists) { made.create() }
                }
            }

            test("creates a directory accessible only to its owner when asked") {
                disk.scratch { directory ->
                    val made = directory.directory("d/e")
                    made.create { ownerOnly() }

                    val expected = permissions("rwx------").takeIf { disk.capabilities.hasPosixAttributes }
                    made.info().permissions shouldBe expected
                    directory.directory("d").info().permissions shouldBe expected
                }
            }

            test("creates missing parents and accepts an existing directory") {
                disk.scratch { directory ->
                    val nested = directory.directory("a/b/c")
                    nested.ensureExists()
                    nested.ensureExists { ownerOnly() }

                    nested.info().isDirectory shouldBe true
                    disk.ensureDirectory(nested.path) shouldBe disk.directory(nested.path)
                }
            }

            test("refuses parents when an entry on the way is a file") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    failing(FileError.NotDirectory) { directory.directory("$FILE_NAME/d").ensureExists() }
                    failing(FileError.NotDirectory) { directory.directory(FILE_NAME).ensureExists() }
                    failing(FileError.AlreadyExists) { directory.directory(file.name).create() }
                }
            }

            test("creates a symbolic link that is read back as written") {
                disk.scratch { directory ->
                    val target = directory.written(FILE_NAME)
                    val link = directory.link(LINK_NAME).create(target.path)

                    link.target() shouldBe target.path
                    val resolved = directory.entry(LINK_NAME).resolve()
                    resolved.shouldBeInstanceOf<DiskLink>()
                    directory.file(LINK_NAME).readText() shouldBe CONTENT
                    failing(FileError.NotLink) { directory.link(FILE_NAME).target() }
                    failing(FileError.AlreadyExists) { link.create(target.path) }
                }
            }

            test("replaces a link at once when asked") {
                disk.scratch { directory ->
                    val first = directory.written(FILE_NAME)
                    val second = directory.written(COPY_NAME, text = OTHER_CONTENT)
                    val link = directory.link(LINK_NAME).create(first.path)
                    link.create(target = second.path, overwrite = true)

                    link.target() shouldBe second.path
                    directory.file(LINK_NAME).readText() shouldBe OTHER_CONTENT
                    val names = directory.list().map { entry -> entry.name }
                    names shouldContainExactly listOf(FILE_NAME, COPY_NAME, LINK_NAME)
                }
            }

            test("keeps what stands in place of a link it cannot replace") {
                disk.scratch { directory ->
                    val taken = directory.created(LINK_NAME)
                    taken.written(FILE_NAME)
                    val target = directory.written(COPY_NAME)

                    val link = directory.link(LINK_NAME)
                    shouldThrow<FileException> { link.create(target = target.path, overwrite = true) }
                    taken.info().isDirectory shouldBe true
                    directory.list().map { entry -> entry.name } shouldContainExactly listOf(COPY_NAME, LINK_NAME)
                    failing(FileError.NotFound) {
                        directory.link("missing/link").create(target = target.path, overwrite = true)
                    }
                }
            }

            test("creates a hard link to the same file") {
                disk.scratch { directory ->
                    val target = directory.written(FILE_NAME)
                    val link = target.hardLinkTo(directory.file(COPY_NAME))

                    link.isSameAs(target) shouldBe true
                    failing(FileError.AlreadyExists) { target.hardLinkTo(link) }
                }
            }
        }

        context("deleting") {
            test("deletes a file, a link and an empty directory") {
                disk.scratch { directory ->
                    val target = directory.written(FILE_NAME)
                    val link = directory.link(LINK_NAME).create(target.path)
                    val empty = directory.created("d")

                    link.delete()
                    empty.delete()

                    target.exists() shouldBe true
                    directory.list() shouldContainExactly listOf(target)
                }
            }

            test("refuses a directory with entries and a missing entry") {
                disk.scratch { directory ->
                    val full = directory.created("d")
                    full.written(FILE_NAME)

                    failing(FileError.NotEmpty) { full.delete() }
                    failing(FileError.NotFound) { directory.file(MISSING).delete() }
                    failing(FileError.NotFound) { disk.delete(directory.file(MISSING).path) }
                }
            }

            test("tells whether an entry was deleted") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    file.deleteIfExists() shouldBe true
                    file.deleteIfExists() shouldBe false
                    disk.deleteIfExists(file.path) shouldBe false
                }
            }

            test("deletes a tree and counts its entries without following a link") {
                disk.scratch { directory ->
                    val outside = directory.created("outside")
                    val kept = outside.written(FILE_NAME)
                    val tree = directory.created("tree")
                    tree.created("a")
                    tree.written("a/b.txt")
                    tree.written("c.txt")
                    tree.link(LINK_NAME).create(outside.path)

                    tree.deleteRecursively() shouldBe TREE_ENTRIES
                    tree.exists() shouldBe false
                    kept.exists() shouldBe true
                }
            }

            test("clears a directory and keeps it") {
                disk.scratch { directory ->
                    val tree = directory.created("tree")
                    tree.created("a")
                    tree.written("a/b.txt")
                    tree.written("c.txt")

                    tree.clear() shouldBe CLEARED
                    tree.isEmpty() shouldBe true
                    tree.exists() shouldBe true
                }
            }

            test("deletes a lone file and nothing for a missing path") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    disk.deleteRecursively(file.path) shouldBe 1
                    disk.deleteRecursively(file.path) shouldBe 0
                    disk.entry(file.path).deleteRecursively() shouldBe 0
                }
            }

            test("stops a tree beyond the walk limits") {
                disk.limited { maxWalkDepth = 1 }.scratch { directory ->
                    directory.directory("a/b/c").ensureExists()

                    failing(FileError.LimitExceeded) { directory.directory("a").deleteRecursively() }
                }
                disk.limited { maxWalkEntries = 1 }.scratch { directory ->
                    val tree = directory.created("a")
                    tree.written("x")
                    tree.written("y")

                    failing(FileError.LimitExceeded) { tree.deleteRecursively() }
                }
                disk.limited { maxListEntries = 1 }.scratch { directory ->
                    val tree = directory.created("a")
                    tree.written("x")
                    tree.written("y")

                    failing(FileError.LimitExceeded) { tree.deleteRecursively() }
                }
            }
        }

        context("copying") {
            test("copies the content and refuses an existing target") {
                disk.scratch { directory ->
                    val source = directory.written(FILE_NAME)
                    val target = source.copyTo(directory.file(COPY_NAME))

                    target.readText() shouldBe CONTENT
                    val failure = failing(FileError.AlreadyExists) { source.copyTo(target) }
                    failure.operation shouldBe FileOperation.Copy
                }
            }

            test("replaces an existing target and keeps the attributes") {
                disk.scratch { directory ->
                    val source = directory.written(FILE_NAME)
                    val target = directory.written(COPY_NAME, text = OTHER_CONTENT)
                    source.copyTo(target) {
                        overwrite()
                        keepAttributes()
                    }

                    target.readText() shouldBe CONTENT
                    target.info().lastModified shouldBe source.info().lastModified
                    target.info().permissions shouldBe source.info().permissions
                }
            }

            test("copies a link as a link or as what it points to") {
                disk.scratch { directory ->
                    val source = directory.written(FILE_NAME)
                    val link = directory.link(LINK_NAME).create(source.path)
                    link.copyTo(directory.link("as-link"))
                    directory.file(LINK_NAME).copyTo(directory.file(AS_FILE))

                    val asLink = directory.entry("as-link").resolve()
                    val asFile = directory.entry(AS_FILE).resolve()
                    asLink.shouldBeInstanceOf<DiskLink>()
                    asFile.shouldBeInstanceOf<DiskFile>()
                    directory.file(AS_FILE).readText() shouldBe CONTENT
                }
            }

            test("copies a directory with its entries and merges into an existing one") {
                disk.scratch { directory ->
                    val source = directory.created("d")
                    source.written(FILE_NAME)
                    source.created("inner").written("b.txt")
                    val target = source.copyTo(directory.directory("e")) { keepAttributes() }

                    target.file(FILE_NAME).readText() shouldBe CONTENT
                    target.file("inner/b.txt").readText() shouldBe CONTENT
                    source.copyTo(target) { overwrite() }
                    target.list().map { entry -> entry.name } shouldContainExactly listOf(FILE_NAME, "inner")
                }
            }

            test("copies content longer than one buffer") {
                disk.scratch { directory ->
                    val bytes = ByteArray(DiskLimits.COPY_BUFFER_SIZE * 2 + 3) { index -> index.toByte() }
                    val source = directory.file(FILE_NAME)
                    source.write(bytes)
                    val target = source.copyTo(directory.file(COPY_NAME))

                    source.contentEquals(target) shouldBe true
                }
            }

            test("reports a missing source") {
                disk.scratch { directory ->
                    failing(FileError.NotFound) { directory.file(MISSING).copyTo(directory.file(COPY_NAME)) }
                }
            }
        }

        context("moving") {
            test("renames and refuses an existing target") {
                disk.scratch { directory ->
                    val source = directory.written(FILE_NAME)
                    val target = source.moveTo(directory.file(COPY_NAME))

                    source.exists() shouldBe false
                    target.readText() shouldBe CONTENT
                    directory.written(FILE_NAME)
                    val failure = failing(FileError.AlreadyExists) { source.moveTo(target) }
                    failure.operation shouldBe FileOperation.Move
                }
            }

            test("replaces an existing target") {
                disk.scratch { directory ->
                    val source = directory.written(FILE_NAME)
                    val target = directory.written(COPY_NAME, text = OTHER_CONTENT)
                    source.moveTo(target) { overwrite() }

                    target.readText() shouldBe CONTENT
                }
            }

            test("moves a directory with its entries") {
                disk.scratch { directory ->
                    val source = directory.created("d")
                    source.written(FILE_NAME)
                    val target = source.moveTo(directory.directory("e"))

                    target.file(FILE_NAME).readText() shouldBe CONTENT
                    disk.move(from = target.path, to = source.path)
                    source.file(FILE_NAME).readText() shouldBe CONTENT
                }
            }

            test("never replaces an existing target when it moves a file, a directory or a link") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val folder = directory.created("d")
                    folder.written(FILE_NAME)
                    val link = directory.link(LINK_NAME).create(file.path)
                    val kept = directory.written(COPY_NAME, text = OTHER_CONTENT)
                    val full = directory.created("e")
                    full.written(FILE_NAME, text = OTHER_CONTENT)
                    val empty = directory.created("f")
                    val sources = listOf(file, folder, link).map { source -> directory.entry(source.name) }
                    val targets = listOf(kept, full, empty, link, file).map { target -> directory.entry(target.name) }

                    sources.forEach { source ->
                        targets.filterNot { target -> target.path == source.path }.forEach { target ->
                            failing(FileError.AlreadyExists) { source.moveTo(target) }
                        }
                    }
                    kept.readText() shouldBe OTHER_CONTENT
                    full.file(FILE_NAME).readText() shouldBe OTHER_CONTENT
                    empty.isEmpty() shouldBe true
                    link.target() shouldBe file.path
                    folder.file(FILE_NAME).readText() shouldBe CONTENT
                    link.renameTo(MISSING).target() shouldBe file.path
                    kept.delete()
                    file.moveTo(kept).readText() shouldBe CONTENT
                    file.exists() shouldBe false
                }
            }

            test("renames within the directory and refuses a name that is no name") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val renamed = file.renameTo(COPY_NAME)

                    renamed.readText() shouldBe CONTENT
                    renamed.path shouldBe directory.file(COPY_NAME).path
                    failing(FileError.InvalidPath) { renamed.renameTo("x/y") }
                    failing(FileError.InvalidPath) { renamed.renameTo("") }
                    failing(FileError.InvalidPath) { disk.roots.first().renameTo("x") }
                    directory.written(FILE_NAME)
                    failing(FileError.AlreadyExists) { renamed.renameTo(FILE_NAME) }
                    val created = directory.created("d")
                    created.renameTo("e").exists() shouldBe true
                }
            }
        }

        context("listing") {
            test("returns the entries sorted by name, each typed") {
                disk.scratch { directory ->
                    directory.written("b")
                    directory.written("a")
                    directory.created("c")
                    directory.link("d").create(directory.file("a").path)

                    directory.list().map { entry -> entry.name } shouldContainExactly listOf("a", "b", "c", "d")
                    directory.files().map { entry -> entry.name } shouldContainExactly listOf("a", "b")
                    directory.directories().map { entry -> entry.name } shouldContainExactly listOf("c")
                    disk.list(directory.path) shouldBe directory.list()
                }
            }

            test("tells whether a directory is empty") {
                disk.scratch { directory ->
                    directory.isEmpty() shouldBe true
                    directory.written("a")
                    directory.written("b")
                    directory.isEmpty() shouldBe false
                }
            }

            test("refuses a directory beyond the list limit and a file") {
                disk.limited { maxListEntries = 1 }.scratch { directory ->
                    directory.written("a")
                    directory.written("b")

                    failing(FileError.LimitExceeded) { directory.list() }
                    failing(FileError.NotDirectory) { directory.directory("a").list() }
                    directory.isEmpty() shouldBe false
                }
            }

            test("finds no entry for a missing path") {
                disk.scratch { directory ->
                    directory.entry(MISSING).resolve() shouldBe null
                    directory.created("d").list() shouldBe emptyList()
                }
            }
        }

        context("paths that do not belong to the disk") {
            test("are refused before the disk is read") {
                failing(FileError.InvalidPath) { disk.exists(disk.foreignPath) }
                failing(FileError.InvalidPath) { disk.file(disk.foreignPath).absolute() }
            }
        }
    }
})
