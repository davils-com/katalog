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
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.time.Instant

private const val FILE_NAME: String = "a.txt"
private const val LINK_NAME: String = "link"
private const val ROOT_USER: String = "root"
private const val MISSING: String = "missing"
private val EPOCH_TIME: Instant = Instant.fromEpochSeconds(1_700_000_000)

class LocalFilesQueriesTest : FunSpec({
    onEveryBackend { files ->
        context("existence and type") {
            test("tells files, directories and missing entries apart") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val missing = directory.resolve(MISSING)

                    exists(path).getOrThrow() shouldBe true
                    exists(missing).getOrThrow() shouldBe false
                    isRegularFile(path).getOrThrow() shouldBe true
                    isRegularFile(missing).getOrThrow() shouldBe false
                    isDirectory(directory).getOrThrow() shouldBe true
                    isDirectory(path).getOrThrow() shouldBe false
                    isOther(path).getOrThrow() shouldBe false
                    isSymbolicLink(path).getOrThrow() shouldBe false
                }
            }

            test("counts a dangling link as missing only when following it") {
                files.scratch { directory ->
                    val link = directory.resolve(LINK_NAME)
                    createSymbolicLink(link, directory.resolve(MISSING)).getOrThrow()

                    exists(link).getOrThrow() shouldBe false
                    exists(link, isFollowingLinks = false).getOrThrow() shouldBe true
                    attributes(link, isFollowingLinks = false).getOrThrow().isSymbolicLink shouldBe true
                }
            }

            test("reports the root of the disk as a directory") {
                val roots = files.roots().getOrThrow()
                val root = roots.first()

                files.isDirectory(root).getOrThrow() shouldBe true
                files.attributes(root).getOrThrow().isDirectory shouldBe true
            }
        }

        context("access") {
            test("tells what the running program may do") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))

                    isReadable(path).getOrThrow() shouldBe true
                    isWritable(path).getOrThrow() shouldBe true
                    isExecutable(directory).getOrThrow() shouldBe true
                    isReadable(directory.resolve(MISSING)).getOrThrow() shouldBe false
                }
            }

            test("denies what the permissions withdraw") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    setWritable(path, isEnabled = false, isOwnerOnly = false).getOrThrow()

                    isWritable(path).getOrThrow() shouldBe (attributes(path).getOrThrow().owner == ROOT_USER)
                    setWritable(path, isEnabled = true).getOrThrow()
                }
            }
        }

        context("hidden entries") {
            test("follow the dot on POSIX and the attribute on Windows") {
                files.scratch { directory ->
                    val hidden = file(directory.resolve(".hidden"))
                    val visible = file(directory.resolve(FILE_NAME))
                    if (style == PathStyle.Windows) {
                        setDosAttribute(
                            hidden,
                            DosAttribute.Hidden,
                            isEnabled = true,
                        ).getOrThrow()
                    }

                    isHidden(hidden).getOrThrow() shouldBe true
                    isHidden(visible).getOrThrow() shouldBe false
                }
            }
        }

        context("identity") {
            test("tells the same file behind two paths apart from another") {
                files.scratch { directory ->
                    val first = file(directory.resolve(FILE_NAME))
                    val second = file(directory.resolve("b.txt"))
                    val link = directory.resolve(LINK_NAME)
                    createSymbolicLink(link, first).getOrThrow()

                    isSameFile(first, first).getOrThrow() shouldBe true
                    isSameFile(first, link).getOrThrow() shouldBe (attributes(first).getOrThrow().key != null)
                    isSameFile(first, second).getOrThrow() shouldBe false
                    isSameFile(first, directory.resolve(MISSING)) shouldFailWith FileError.NotFound
                }
            }

            test("gives a file a key and its length") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val found = attributes(path).getOrThrow()

                    size(path).getOrThrow() shouldBe CONTENT.length.toLong()
                    found.size shouldBe CONTENT.length.toLong()
                    found.isRegularFile shouldBe true
                    found.isOther shouldBe false
                    val again = attributes(path).getOrThrow()
                    found shouldBe again
                    found.hashCode() shouldBe again.hashCode()
                    found.toString() shouldNotBe ""
                }
            }
        }

        context("attributes") {
            test("sets the times of a file") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    setLastModified(path, EPOCH_TIME).getOrThrow()
                    setTimes(path, lastModified = null, lastAccess = EPOCH_TIME).getOrThrow()

                    attributes(path).getOrThrow().lastModified shouldBe EPOCH_TIME
                    attributes(path).getOrThrow().lastAccess shouldBe EPOCH_TIME
                }
            }

            test("refuses POSIX permissions on Windows").config(enabledIf = { files.style == PathStyle.Windows }) {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))

                    setPermissions(path, PosixPermission.OWNER_ONLY_FILE) shouldFailWith FileError.Unsupported
                    setReadable(path, isEnabled = false) shouldFailWith FileError.Unsupported
                }
            }

            test("sets and withdraws permissions").config(enabledIf = { files.style == PathStyle.Posix }) {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    setPermissions(path, PosixPermission.OWNER_ONLY_FILE).getOrThrow()
                    attributes(path).getOrThrow().permissions shouldBe PosixPermission.OWNER_ONLY_FILE

                    setExecutable(path, isEnabled = true, isOwnerOnly = false).getOrThrow()
                    setReadable(path, isEnabled = true, isOwnerOnly = false).getOrThrow()
                    setReadable(path, isEnabled = false).getOrThrow()
                    setReadOnly(path).getOrThrow()

                    attributes(path).getOrThrow().permissions shouldBe setOf(
                        PosixPermission.OwnerExecute,
                        PosixPermission.GroupRead,
                        PosixPermission.GroupExecute,
                        PosixPermission.OthersRead,
                        PosixPermission.OthersExecute,
                    )
                }
            }

            test("keeps the owner it is given and refuses an unknown one") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val found = attributes(path).getOrThrow()

                    setOwner(path, owner = found.owner, group = found.group).errorOrNull() shouldBe null
                    setOwner(path, owner = "no-such-user-of-katalog") shouldFailWith FileError.NotFound
                }
            }

            test("changes the attributes of Windows only there") {
                files.scratch { directory ->
                    val path = file(directory.resolve(FILE_NAME))
                    val outcome = setDosAttribute(path, DosAttribute.Archive, isEnabled = true)

                    outcome.errorOrNull() shouldBe FileError.Unsupported.takeIf { style == PathStyle.Posix }
                }
            }
        }
    }
})
