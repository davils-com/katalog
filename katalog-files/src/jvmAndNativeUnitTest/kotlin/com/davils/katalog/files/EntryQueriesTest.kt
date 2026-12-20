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
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Instant

private const val FILE_NAME: String = "a.txt"
private const val LINK_NAME: String = "link"
private const val ROOT_USER: String = "root"
private const val MISSING: String = "missing"
private val EPOCH_TIME: Instant = Instant.fromEpochSeconds(1_700_000_000)
private val OWNER_ONLY: Permissions = permissions("rw-------")

class EntryQueriesTest : FunSpec({
    onEveryBackend { disk ->
        context("existence and type") {
            test("tells files, directories and missing entries apart") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val missing = directory.file(MISSING)

                    file.exists() shouldBe true
                    missing.exists() shouldBe false
                    disk.exists(file.path) shouldBe true
                    file.info().isFile shouldBe true
                    file.info().isDirectory shouldBe false
                    file.info().isOther shouldBe false
                    file.info().isLink shouldBe false
                    directory.info().isDirectory shouldBe true
                    missing.infoOrNull() shouldBe null
                    disk.infoOrNull(missing.path) shouldBe null
                    disk.info(file.path).size shouldBe CONTENT.length.bytes
                    val resolvedFile = disk.entry(file.path).resolve()
                    val resolvedDirectory = disk.entry(directory.path).resolve()
                    resolvedFile.shouldBeInstanceOf<DiskFile>()
                    resolvedDirectory.shouldBeInstanceOf<DiskDirectory>()
                    failing(FileError.NotFound) { missing.info() }
                }
            }

            test("counts a dangling link as missing only when following it") {
                disk.scratch { directory ->
                    val link = directory.link(LINK_NAME).create(directory.file(MISSING).path)

                    directory.file(LINK_NAME).exists() shouldBe false
                    link.exists() shouldBe true
                    link.info().isLink shouldBe true
                    disk.entry(link.path).exists() shouldBe true
                    val entry = disk.entry(link.path)
                    entry.info().isLink shouldBe true
                    entry.infoOrNull() shouldNotBe null
                    disk.entry(directory.file(MISSING).path).infoOrNull() shouldBe null
                }
            }

            test("reports the root of the disk as a directory") {
                val root = disk.roots.first()

                root.info().isDirectory shouldBe true
                val resolved = disk.entry(root.path).resolve()
                resolved.shouldBeInstanceOf<DiskDirectory>()
            }
        }

        context("access") {
            test("tells what the running program may do") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    file.access().isReadable shouldBe true
                    file.access().isWritable shouldBe true
                    directory.access().isExecutable shouldBe true
                    val missing = directory.file(MISSING)
                    missing.access().isReadable shouldBe false
                    val lost = directory.directory(MISSING).file(FILE_NAME)
                    lost.access().isReadable shouldBe false
                }
            }

            test("denies what a read-only entry withdraws") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    file.setReadOnly(true)

                    file.access().isWritable shouldBe (file.info().owner == ROOT_USER)
                    file.setReadOnly(false)
                    file.access().isWritable shouldBe true
                }
            }
        }

        context("hidden entries") {
            test("follow the dot on POSIX and the attribute on Windows") {
                disk.scratch { directory ->
                    val hidden = directory.written(".hidden")
                    val visible = directory.written(FILE_NAME)
                    if (disk.style == PathStyle.Windows) hidden.setDosAttribute(DosAttribute.Hidden, enabled = true)

                    hidden.isHidden() shouldBe true
                    visible.isHidden() shouldBe false
                }
            }
        }

        context("identity") {
            test("tells the same file behind two paths apart from another") {
                disk.scratch { directory ->
                    val first = directory.written(FILE_NAME)
                    val second = directory.written("b.txt")
                    directory.link(LINK_NAME).create(first.path)
                    val throughLink = directory.file(LINK_NAME)

                    first.isSameAs(first) shouldBe true
                    first.isSameAs(throughLink) shouldBe true
                    first.isSameAs(second) shouldBe false
                    failing(FileError.NotFound) { first.isSameAs(directory.file(MISSING)) }
                }
            }

            test("gives a file a key and its length") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val found = file.info()

                    file.size() shouldBe CONTENT.length.bytes
                    found.size shouldBe CONTENT.length.bytes
                    found.isFile shouldBe true
                    val again = file.info()
                    found shouldBe again
                    found.hashCode() shouldBe again.hashCode()
                    found.toString() shouldNotBe ""
                }
            }

            test("resolves the real and the absolute path") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    directory.link(LINK_NAME).create(file.path)

                    directory.file(LINK_NAME).realPath() shouldBe file.realPath()
                    disk.entry(directory.file(LINK_NAME).path).realPath() shouldBe file.realPath()
                    file.absolute() shouldBe file.path
                    disk.entry(file.path).absolute() shouldBe file.path
                    failing(FileError.NotFound) { directory.file(MISSING).realPath() }
                }
            }
        }

        context("attributes") {
            test("sets the times of a file") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    file.setLastModified(EPOCH_TIME)
                    file.setLastAccess(EPOCH_TIME)

                    file.lastModified() shouldBe EPOCH_TIME
                    file.info().lastAccess shouldBe EPOCH_TIME
                }
            }

            test("refuses POSIX permissions on Windows").config(enabledIf = { disk.style == PathStyle.Windows }) {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    failing(FileError.Unsupported) { file.setPermissions(OWNER_ONLY) }
                }
            }

            test("sets and withdraws permissions").config(enabledIf = { disk.style == PathStyle.Posix }) {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    file.setPermissions(OWNER_ONLY)
                    file.info().permissions shouldBe OWNER_ONLY

                    file.permissions {
                        owner(read, write, execute)
                        group(read)
                    }
                    file.setReadOnly(true)
                    file.info().permissions shouldBe permissions("r-xr-----")
                    file.setReadOnly(false)
                    file.info().permissions shouldBe permissions("rwxr-----")
                }
            }

            test("keeps the owner it is given and refuses an unknown one") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val found = file.info()

                    val unknown = FileError.NotFound.takeIf { disk.capabilities.hasPosixAttributes }
                    found.owner?.let { owner -> file.setOwner(owner = owner, group = found.group) }
                    failing(unknown ?: FileError.Unsupported) { file.setOwner(owner = "no-such-user-of-katalog") }
                }
            }

            test("changes the attributes of Windows only there") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)
                    val outcome = attempt { file.setDosAttribute(DosAttribute.Archive, enabled = true) }

                    val expected = FileError.Unsupported.takeIf { disk.style == PathStyle.Posix }
                    outcome.exceptionOrNull()?.error shouldBe expected
                }
            }
        }
    }
})
