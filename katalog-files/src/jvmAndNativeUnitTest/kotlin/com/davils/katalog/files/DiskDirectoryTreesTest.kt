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
import com.davils.kore.core.size.bytes
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.toList

private const val LINK_NAME: String = "link"
private const val TEMPORARY_PREFIX: String = "pre-"
private const val TEMPORARY_SUFFIX: String = ".suf"
private const val TOKEN_LENGTH: Int = 32
private const val MISSING: String = "missing"
private const val FOLLOWED_ENTRIES: Int = 3
private const val SOURCE: String = "source"
private const val TARGET: String = "target"
private const val MIRROR: String = "mirror"
private const val SURPLUS: String = "surplus"
private const val TWO_LEVELS: Int = 3
private const val MIRRORED: Int = 5
private const val REPLACED: Int = 3

class DiskDirectoryTreesTest : FunSpec({
    onEveryBackend { disk ->
        context("walking") {
            test("visits the start, every directory before its entries and the entries sorted") {
                disk.scratch { directory ->
                    directory.created("b")
                    directory.written("b/y")
                    directory.written("a")
                    directory.written("b/x")

                    val entries = directory.walk().toList()

                    val separator = disk.style.separator
                    entries.map { entry -> entry.relativePath.toString() } shouldContainExactly
                        listOf("", "a", "b", "b${separator}x", "b${separator}y")
                    entries.map { entry -> entry.depth } shouldContainExactly listOf(0, 1, 1, 2, 2)
                    entries.map { entry -> entry.path } shouldContainExactly entries.map { entry -> entry.entry.path }
                    entries.first().entry.shouldBeInstanceOf<DiskDirectory>()
                    entries[1].info.isFile shouldBe true
                }
            }

            test("stops at the given depth and filters by patterns") {
                disk.scratch { directory ->
                    directory.directory("a/b").ensureExists()
                    directory.written("a/b/c.kt")
                    directory.written("a/d.txt")
                    directory.directory("build").ensureExists()
                    directory.written("build/e.kt")

                    directory.walk { maxDepth = 0 }.toList().size shouldBe 1
                    directory.walk { maxDepth = 1 }.toList().size shouldBe TWO_LEVELS
                    val filtered = directory.walk {
                        include("**/*.kt")
                        exclude("build")
                    }
                    val sources = filtered.toList()
                    sources.map { found -> found.entry.name } shouldContainExactly listOf("c.kt")
                    val found = directory.find("**/*.kt").toList()
                    val names = found.map { file -> file.name }
                    names shouldContainExactly listOf("c.kt", "e.kt")
                    val direct = directory.find(glob("a/*")).toList()
                    direct.map { file -> file.name } shouldContainExactly listOf("d.txt")
                }
            }

            test("adds up the lengths of the files") {
                disk.scratch { directory ->
                    directory.written("a")
                    directory.created("b").written("c", text = OTHER_CONTENT)

                    directory.size() shouldBe (CONTENT.length + OTHER_CONTENT.length).bytes
                }
            }

            test("refuses a depth outside the configured range and a pattern that is no glob") {
                shouldThrow<IllegalArgumentException> { disk.current.walk { maxDepth = -1 } }
                val deep = DiskLimits.MAX_WALK_DEPTH + 1
                shouldThrow<IllegalArgumentException> { disk.current.walk { maxDepth = deep } }
                shouldThrow<IllegalArgumentException> { disk.current.walk { include("{a") } }
                shouldThrow<IllegalArgumentException> { disk.current.find("[a") }
            }

            test("reports a link without entering it unless asked") {
                disk.scratch { directory ->
                    val target = directory.created(TARGET)
                    target.written("inside")
                    val tree = directory.created("tree")
                    tree.link(LINK_NAME).create(target.path)

                    val plain = tree.walk().toList()
                    plain.size shouldBe 2
                    plain.last().entry.shouldBeInstanceOf<DiskLink>()
                    tree.walk { followLinks = true }.toList().size shouldBe FOLLOWED_ENTRIES
                }
            }

            test("refuses a link back to a directory on its branch") {
                disk.scratch { directory ->
                    val tree = directory.created("tree")
                    tree.link(LINK_NAME).create(tree.path)

                    failing(FileError.LinkLoop) { tree.walk { followLinks = true }.toList() }
                }
            }

            test("stops beyond the entry and the list limits") {
                disk.limited { maxWalkEntries = 2 }.scratch { directory ->
                    directory.written("a")
                    directory.written("b")

                    failing(FileError.LimitExceeded) { directory.walk().toList() }
                }
                disk.limited { maxListEntries = 1 }.scratch { directory ->
                    directory.written("a")
                    directory.written("b")

                    val failure = failing(FileError.LimitExceeded) { directory.walk().toList() }
                    failure.operation shouldBe FileOperation.Walk
                }
            }

            test("reports a missing start") {
                disk.scratch { directory ->
                    val missing = directory.directory(MISSING).walk()
                    failing(FileError.NotFound) { missing.toList() }
                }
            }
        }

        context("copying trees") {
            test("decides every conflict as asked") {
                disk.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.written("a")
                    source.written("b")
                    val target = directory.created(TARGET)
                    target.written("a", text = OTHER_CONTENT)
                    target.written("b", text = OTHER_CONTENT)

                    failing(FileError.AlreadyExists) { source.copyTo(target) }
                    source.copyTo(target) {
                        onConflict { entry -> Conflict.Overwrite.takeIf { entry.name == "a" } ?: Conflict.Skip }
                    }
                    target.file("a").readText() shouldBe CONTENT
                    target.file("b").readText() shouldBe OTHER_CONTENT
                }
            }

            test("replaces a directory by a file and a file by a directory") {
                disk.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.written("x")
                    source.created("y").written("z")
                    val target = directory.created(TARGET)
                    target.created("x").written("deep")
                    target.written("y")

                    source.copyTo(target) { overwrite() }
                    target.file("x").readText() shouldBe CONTENT
                    target.file("y/z").readText() shouldBe CONTENT
                }
            }

            test("refuses a target inside the source and creates missing parents when asked") {
                disk.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.written("a")

                    failing(FileError.InvalidPath) { source.copyTo(source.directory("inner")) }
                    failing(FileError.NotFound) { source.copyTo(directory.directory("x/y")) }
                    source.copyTo(directory.directory("x/y")) { createParents() }
                    directory.file("x/y/a").readText() shouldBe CONTENT
                    disk.copy(from = source.path, to = directory.directory("z").path)
                    directory.file("z/a").readText() shouldBe CONTENT
                }
            }

            test("stops beyond the walk limits") {
                disk.limited { maxWalkEntries = 2 }.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.written("a")
                    source.written("b")

                    failing(FileError.LimitExceeded) { source.copyTo(directory.directory(TARGET)) }
                }
                disk.limited { maxWalkDepth = 1 }.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.directory("a/b").ensureExists()

                    failing(FileError.LimitExceeded) { source.copyTo(directory.directory(TARGET)) }
                }
            }
        }

        context("mirroring") {
            test("copies what is new or changed and deletes what only the mirror holds when asked") {
                disk.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.written("a")
                    source.created("d").written("b")
                    source.link(LINK_NAME).create(source.file("a").path)
                    val mirror = directory.directory(MIRROR)

                    source.syncTo(mirror) shouldBe MIRRORED
                    mirror.file("d/b").readText() shouldBe CONTENT
                    source.syncTo(mirror) shouldBe 0

                    source.file("a").write(OTHER_CONTENT)
                    mirror.written(SURPLUS)
                    source.syncTo(mirror) shouldBe 1
                    mirror.file("a").readText() shouldBe OTHER_CONTENT
                    mirror.file(SURPLUS).exists() shouldBe true
                    source.syncTo(mirror) { delete() } shouldBe 1
                    mirror.file(SURPLUS).exists() shouldBe false
                }
            }

            test("replaces entries whose type or link target changed") {
                disk.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.written("a")
                    source.written("b")
                    source.link(LINK_NAME).create(source.file("a").path)
                    val mirror = directory.created(MIRROR)
                    mirror.created("a")
                    mirror.link(LINK_NAME).create(source.file("b").path)

                    source.syncTo(mirror) shouldBe REPLACED
                    mirror.file("a").readText() shouldBe CONTENT
                    mirror.link(LINK_NAME).target() shouldBe source.file("a").path
                }
            }

            test("refuses a mirror inside the source or in place of a file") {
                disk.scratch { directory ->
                    val source = directory.created(SOURCE)
                    directory.written("file")

                    failing(FileError.InvalidPath) { source.syncTo(source.directory("inner")) }
                    failing(FileError.NotDirectory) { source.syncTo(directory.directory("file")) }
                }
            }

            test("stops beyond the walk limits") {
                disk.limited { maxWalkEntries = 1 }.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.written("a")
                    source.written("b")

                    failing(FileError.LimitExceeded) { source.syncTo(directory.directory(MIRROR)) }
                }
                disk.limited { maxWalkDepth = 1 }.scratch { directory ->
                    val source = directory.created(SOURCE)
                    source.directory("a/b").ensureExists()

                    failing(FileError.LimitExceeded) { source.syncTo(directory.directory(MIRROR)) }
                }
            }
        }

        context("the system") {
            test("gives absolute directories and roots") {
                val current = disk.current
                val temp = disk.temp
                val home = disk.home
                current.path.isAbsolute shouldBe true
                temp.path.isAbsolute shouldBe true
                home.path.isAbsolute shouldBe true
                disk.roots.all { root -> root.path.isAbsolute } shouldBe true
                disk.file("a").absolute() shouldBe disk.current.path.resolve("a")
                (disk.home / "a").path shouldBe disk.home.path.resolve("a")
            }

            test("describes the store of a path") {
                disk.scratch { directory ->
                    val store = disk.store(directory.path)

                    (store.total > DataSize.ZERO) shouldBe true
                    (store.usable <= store.total) shouldBe true
                    (store.free <= store.total) shouldBe true
                    store.name shouldNotBe null
                    store.type shouldNotBe null
                    store.isReadOnly shouldBe false
                    disk.store(directory.path).name shouldBe store.name
                    store.toString() shouldStartWith "Store("
                    failing(FileError.NotFound) { disk.store(directory.file(MISSING).path) }
                }
            }

            test("tells what the backend guarantees") {
                val capabilities = disk.capabilities

                capabilities.hasPosixAttributes shouldBe (disk.style == PathStyle.Posix)
                capabilities.isAccessConfined shouldBe (capabilities.isConfined || disk.style == PathStyle.Posix)
                capabilities shouldBe disk.capabilities
                capabilities.toString() shouldStartWith "FilesCapabilities("
                disk.toString() shouldStartWith "Disk("
            }
        }

        context("temporary entries") {
            test("creates a private file with an unpredictable name") {
                disk.scratch { directory ->
                    val created = disk.tempFile(
                        prefix = TEMPORARY_PREFIX,
                        suffix = TEMPORARY_SUFFIX,
                        parent = directory,
                    )

                    created.name shouldStartWith TEMPORARY_PREFIX
                    created.name.length shouldBe TEMPORARY_PREFIX.length + TOKEN_LENGTH + TEMPORARY_SUFFIX.length
                    val expected = permissions("rw-------").takeIf { disk.capabilities.hasPosixAttributes }
                    created.info().permissions shouldBe expected
                    disk.tempFile(parent = directory) shouldNotBe disk.tempFile(parent = directory)
                }
            }

            test("creates a private directory that its closing deletes") {
                val created = disk.tempDirectory(prefix = TEMPORARY_PREFIX)
                created.use { directory ->
                    directory.written("a")
                    val expected = permissions("rwx------").takeIf { disk.capabilities.hasPosixAttributes }
                    directory.info().permissions shouldBe expected
                }

                created.exists() shouldBe false
                created.close()
            }

            test("refuses a prefix that is no part of a name and one that is too long") {
                disk.scratch { directory ->
                    failing(FileError.InvalidPath) { disk.tempFile(prefix = "a/b", parent = directory) }
                    val long = "x".repeat(DiskLimits.MAX_TEMPORARY_AFFIX_LENGTH + 1)
                    failing(FileError.InvalidPath) { disk.tempFile(suffix = long, parent = directory) }
                    failing(FileError.NotFound) { disk.tempFile(parent = directory.directory(MISSING)) }
                }
            }

            test("deletes a temporary directory and file after their block") {
                val kept = ArrayList<Entry>()
                val result = disk.withTempDirectory { directory ->
                    kept.add(directory)
                    directory.written("a")
                    CONTENT
                }
                val other = disk.withTempFile(suffix = ".json") { file ->
                    kept.add(file)
                    file.write(OTHER_CONTENT)
                    file.readText()
                }

                result shouldBe CONTENT
                other shouldBe OTHER_CONTENT
                kept.none { entry -> entry.exists() } shouldBe true
            }
        }
    }
})
