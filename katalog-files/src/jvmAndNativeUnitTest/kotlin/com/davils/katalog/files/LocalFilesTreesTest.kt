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
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldStartWith

private const val LINK_NAME: String = "link"
private const val TEMPORARY_PREFIX: String = "pre-"
private const val TEMPORARY_SUFFIX: String = ".suf"
private const val TOKEN_LENGTH: Int = 32
private const val MISSING: String = "missing"
private const val FOLLOWED_ENTRIES: Int = 3

class LocalFilesTreesTest : FunSpec({
    onEveryBackend { files ->
        context("walking") {
            test("visits the start, every directory before its entries and the entries sorted") {
                files.scratch { directory ->
                    directory(directory.resolve("b"))
                    file(directory.resolve("b/y"))
                    file(directory.resolve("a"))
                    file(directory.resolve("b/x"))

                    val entries = walk(directory).getOrThrow()

                    entries.map { entry -> directory.relativize(entry.path).toString() } shouldContainExactly
                        listOf("", "a", "b", "b${style.separator}x", "b${style.separator}y")
                    entries.map { entry -> entry.depth } shouldContainExactly listOf(0, 1, 1, 2, 2)
                }
            }

            test("stops at the given depth and finds what a predicate accepts") {
                files.scratch { directory ->
                    createDirectories(directory.resolve("a/b")).getOrThrow()
                    file(directory.resolve("a/b/c"))

                    walk(directory, maxDepth = 0).getOrThrow().size shouldBe 1
                    walk(directory, maxDepth = 1).getOrThrow().size shouldBe 2
                    val found = find(directory) { entry -> entry.attributes.isRegularFile }.getOrThrow()
                    found.map { it.path } shouldContainExactly listOf(directory.resolve("a/b/c"))
                }
            }

            test("refuses a depth outside the configured range") {
                shouldThrow<IllegalArgumentException> { files.walk(FilePath.parse(""), maxDepth = -1) }
            }

            test("reports a link without entering it unless asked") {
                files.scratch { directory ->
                    val target = directory(directory.resolve("target"))
                    file(target.resolve("inside"))
                    val tree = directory(directory.resolve("tree"))
                    createSymbolicLink(tree.resolve(LINK_NAME), target).getOrThrow()

                    walk(tree).getOrThrow().size shouldBe 2
                    walk(tree, isFollowingLinks = true).getOrThrow().size shouldBe FOLLOWED_ENTRIES
                }
            }

            test("refuses a link back to a directory on its branch") {
                files.scratch { directory ->
                    val tree = directory(directory.resolve("tree"))
                    createSymbolicLink(link = tree.resolve(LINK_NAME), target = tree).getOrThrow()

                    walk(tree, isFollowingLinks = true) shouldFailWith FileError.LinkLoop
                }
            }

            test("stops beyond the entry and the list limits") {
                files { maxWalkEntries = 2 }.scratch { directory ->
                    file(directory.resolve("a"))
                    file(directory.resolve("b"))

                    walk(directory) shouldFailWith FileError.LimitExceeded
                }
                files { maxListEntries = 1 }.scratch { directory ->
                    file(directory.resolve("a"))
                    file(directory.resolve("b"))

                    walk(directory) shouldFailWith FileError.LimitExceeded
                }
            }

            test("reports a missing start") {
                files.scratch { directory ->
                    walk(directory.resolve(MISSING)) shouldFailWith FileError.NotFound
                }
            }
        }

        context("the system") {
            test("gives absolute directories and roots") {
                files.currentDirectory().getOrThrow().isAbsolute shouldBe true
                files.temporaryDirectory().getOrThrow().isAbsolute shouldBe true
                val roots = files.roots().getOrThrow()
                roots.all { root -> root.isAbsolute } shouldBe true
                val current = files.currentDirectory().getOrThrow()
                files.absolutePath(FilePath.parse("a")).getOrThrow() shouldBe current.resolve("a")
            }

            test("resolves the real path through a link") {
                files.scratch { directory ->
                    val target = directory(directory.resolve("target"))
                    createSymbolicLink(directory.resolve(LINK_NAME), target).getOrThrow()

                    realPath(directory.resolve(LINK_NAME)).getOrThrow() shouldBe realPath(target).getOrThrow()
                    realPath(directory.resolve(MISSING)) shouldFailWith FileError.NotFound
                }
            }

            test("describes the store of a path") {
                files.scratch { directory ->
                    val store = store(directory).getOrThrow()

                    (store.totalSpace > 0) shouldBe true
                    (store.usableSpace <= store.totalSpace) shouldBe true
                    store shouldBe store(directory).getOrThrow()
                    store.toString() shouldStartWith "FileStore("
                }
            }

            test("tells what the backend guarantees") {
                val capabilities = files.capabilities

                capabilities.hasPosixAttributes shouldBe (files.style == PathStyle.Posix)
                capabilities shouldBe files.capabilities
                capabilities.toString() shouldStartWith "FilesCapabilities("
                files.toString() shouldStartWith "LocalFiles("
            }
        }

        context("temporary entries") {
            test("creates a private file with an unpredictable name") {
                files.scratch { directory ->
                    val created = createTempFile(
                        directory,
                        prefix = TEMPORARY_PREFIX,
                        suffix = TEMPORARY_SUFFIX,
                    ).getOrThrow()
                    val name = created.name.orEmpty()

                    name shouldStartWith TEMPORARY_PREFIX
                    name.length shouldBe TEMPORARY_PREFIX.length + TOKEN_LENGTH + TEMPORARY_SUFFIX.length
                    attributes(
                        created,
                    ).getOrThrow().permissions shouldBe
                        PosixPermission.OWNER_ONLY_FILE.takeIf { style == PathStyle.Posix }
                    createTempFile(directory).getOrThrow() shouldNotBe createTempFile(directory).getOrThrow()
                }
            }

            test("creates a private directory in the temporary directory") {
                val created = files.createTempDirectory(prefix = TEMPORARY_PREFIX).getOrThrow()

                files.attributes(created).getOrThrow().permissions shouldBe
                    PosixPermission.OWNER_ONLY_DIRECTORY.takeIf { files.style == PathStyle.Posix }
                files.delete(created).getOrThrow()
            }

            test("refuses a prefix that is no part of a name and one that is too long") {
                files.scratch { directory ->
                    createTempFile(directory, prefix = "a/b") shouldFailWith FileError.InvalidPath
                    createTempFile(
                        directory,
                        suffix = "x".repeat(FilesLimits.MAX_TEMPORARY_AFFIX_LENGTH + 1),
                    ) shouldFailWith
                        FileError.InvalidPath
                    createTempFile(directory.resolve(MISSING)) shouldFailWith FileError.NotFound
                }
            }

            test("deletes a temporary directory after its block") {
                val kept = ArrayList<FilePath>()
                val result = files.withTemporaryDirectory { directory ->
                    kept.add(directory)
                    files.file(directory.resolve("a"))
                    CONTENT
                }

                result.getOrThrow() shouldBe CONTENT
                files.exists(kept.single()).getOrThrow() shouldBe false
            }
        }
    }
})
