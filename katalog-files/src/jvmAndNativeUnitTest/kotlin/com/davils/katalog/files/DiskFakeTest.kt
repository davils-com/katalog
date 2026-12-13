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
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FakeBackend
import com.davils.katalog.files.internal.disk.FakeDirectory
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.altered
import com.davils.katalog.files.internal.disk.attributesOf
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val UNPARSABLE: String = "a\u0000b"
private const val LONG_AFFIX_LENGTH: Int = DiskLimits.MAX_TEMPORARY_AFFIX_LENGTH + 1
private val ROOT: FilePath = FilePath.parse("/", PathStyle.Posix)
private val LINK: FilePath = FilePath.parse("/data/link", PathStyle.Posix)
private val FILE: FilePath = FilePath.parse("C:\\data\\a.txt", PathStyle.Windows)

private val withoutKeys: Alteration = Alteration(
    attributes = { _, found -> found.map { attributes -> attributes.altered(key = null) } },
)

private val refused: Alteration = Alteration(attributes = { _, _ -> FileError.AccessDenied.failed() })

private const val STAGED_PREFIX: String = ".staged-"

private val acrossStores: Alteration = Alteration(
    rename = { name, renamed ->
        when (name.startsWith(STAGED_PREFIX)) {
            true -> renamed()
            false -> FileError.CrossDevice.failed()
        }
    },
)

class DiskFakeTest : FunSpec({
    val local = disk()

    fun posixDisk(directory: FakeDirectory = FakeDirectory()): Disk =
        Disk(configuration = local.configuration, backend = FakeBackend(PathStyle.Posix, directory))

    fun windowsDisk(directory: DirectoryHandle): Disk =
        Disk(configuration = local.configuration, backend = FakeBackend(PathStyle.Windows, directory))

    fun withDos(attributes: Set<DosAttribute>?): Disk =
        windowsDisk(FakeDirectory(found = Raw.Ok(attributesOf(dosAttributes = attributes))))

    context("comparing files") {
        test("never takes two files without keys for the same") {
            local.scratch { directory ->
                val first = directory.written("a")
                val second = directory.written("b")

                val disk = altered(withoutKeys)

                disk.file(first.path).isSameAs(disk.file(second.path)) shouldBe false
            }
        }

        test("asks the backend about two files without keys and never about two links") {
            local.scratch { directory ->
                val first = directory.written("a")
                val second = directory.written("b")
                val asked = ArrayList<FilePath>()
                val answering = Alteration(
                    attributes = withoutKeys.attributes,
                    sameFile = { path, _, _ ->
                        asked.add(path)
                        Raw.Ok(true)
                    },
                )

                val disk = altered(answering)

                disk.file(first.path).isSameAs(disk.file(second.path)) shouldBe true
                asked shouldContainExactly listOf(first.path)
                disk.link(first.path).isSameAs(disk.link(second.path)) shouldBe false
                asked shouldContainExactly listOf(first.path)
            }
        }
    }

    context("asking for an entry") {
        test("passes on a refusal other than a missing entry") {
            local.scratch { directory ->
                val file = directory.written("a")

                val refusing = altered(refused).file(file.path)
                failing(FileError.AccessDenied) { refusing.exists() }
            }
        }

        test("takes the root for not hidden") {
            val root = posixDisk().directory(ROOT)
            root.isHidden() shouldBe false
        }
    }

    context("changing permissions") {
        test("refuses a read-only change of an entry without permissions") {
            val directory = FakeDirectory(found = Raw.Ok(attributesOf(permissions = null)))

            val file = posixDisk(directory).file(LINK)
            failing(FileError.Unsupported) { file.setReadOnly(true) }
        }

        test("takes the write permissions from everyone and gives the owner its own back") {
            val granted = setOf(PosixPermission.OwnerRead, PosixPermission.GroupRead, PosixPermission.GroupWrite)
            val directory = FakeDirectory(found = Raw.Ok(attributesOf(permissions = granted)), permitted = done)
            val file = posixDisk(directory).file(LINK)

            file.setReadOnly(true)
            file.setReadOnly(false)

            directory.permissionChanges shouldBe listOf(
                setOf(PosixPermission.OwnerRead, PosixPermission.GroupRead),
                granted + PosixPermission.OwnerWrite,
            )
        }

        test("keeps the permissions of the file a write replaces") {
            local.scratch { directory ->
                val kept = setOf(PosixPermission.OwnerRead, PosixPermission.OwnerWrite, PosixPermission.GroupRead)
                val changes = ArrayList<Set<PosixPermission>>()
                val alteration = Alteration(
                    attributes = { _, found -> found.map { attributes -> attributes.altered(permissions = kept) } },
                    setPermissions = { _, permissions, _ ->
                        changes.add(permissions)
                        done
                    },
                )
                val disk = local.altered(alteration)
                val existing = disk.file(directory.written("a").path)
                val fresh = disk.file(directory.path.resolve("b"))

                existing.write("replaced")
                fresh.write("new")

                changes shouldBe listOf(kept)
                existing.readText() shouldBe "replaced"
            }
        }
    }

    context("reading links") {
        test("refuses a target that is no path") {
            val disk = posixDisk(FakeDirectory(link = Raw.Ok(UNPARSABLE)))

            failing(FileError.InvalidPath) { disk.link(LINK).target() }
            disk.directory(ROOT).confined { root ->
                failing(FileError.InvalidPath) { root.link("link").target() }
            }
        }
    }

    context("making temporary entries") {
        test("passes on a missing temporary directory") {
            val disk = posixDisk()

            failing(FileError.AccessDenied) { disk.withTempDirectory { true } }
            failing(FileError.AccessDenied) { disk.tempFile() }
            failing(FileError.AccessDenied) { disk.tempDirectory() }
        }

        test("refuses an affix beyond its limit") {
            val long = "a".repeat(LONG_AFFIX_LENGTH)
            val disk = posixDisk()

            failing(FileError.InvalidPath) { disk.tempFile(prefix = long, parent = disk.directory(ROOT)) }
        }
    }

    context("moving across file stores") {
        test("refuses without allowCopy and copies and deletes with it") {
            local.scratch { directory ->
                val disk = altered(acrossStores)
                val source = disk.directory(directory.path).written("a")
                val tree = disk.directory(directory.path).created("tree")
                tree.written("b")

                failing(FileError.CrossDevice) { source.moveTo(disk.file(directory.file("c").path)) }
                source.moveTo(disk.file(directory.file("c").path)) { allowCopy() }
                tree.moveTo(disk.directory(directory.directory("moved").path)) { allowCopy() }

                source.exists() shouldBe false
                directory.file("c").readText() shouldBe CONTENT
                directory.file("moved/b").readText() shouldBe CONTENT
                tree.exists() shouldBe false
            }
        }

        test("replaces a target when asked and removes the copy when the source stays") {
            local.scratch { directory ->
                val sticky = Alteration(
                    rename = acrossStores.rename,
                    delete = { name, deleted ->
                        FileError.AccessDenied.failed().takeIf { name == "a" } ?: deleted()
                    },
                )
                val disk = altered(sticky)
                val source = disk.directory(directory.path).written("a")
                directory.written("b", text = OTHER_CONTENT)

                failing(FileError.AccessDenied) {
                    source.moveTo(disk.file(directory.file("b").path)) {
                        overwrite()
                        allowCopy()
                    }
                }
                directory.file("a").readText() shouldBe CONTENT
                directory.file("b").exists() shouldBe false
            }
        }
    }

    context("the system") {
        test("refuses a missing root list and a store it cannot read") {
            val disk = posixDisk()

            disk.roots shouldBe emptyList()
            failing(FileError.Unsupported) { disk.store(ROOT) }
            failing(FileError.AccessDenied) { disk.temp }
        }
    }

    context("hiding on Windows") {
        test("reads the hidden attribute of DOS") {
            val hidden = withDos(setOf(DosAttribute.Hidden)).file(FILE)
            val readOnly = withDos(setOf(DosAttribute.ReadOnly)).file(FILE)
            val bare = withDos(null).file(FILE)
            hidden.isHidden() shouldBe true
            readOnly.isHidden() shouldBe false
            bare.isHidden() shouldBe false
        }

        test("passes on a failure to read the attributes") {
            val file = windowsDisk(FakeDirectory()).file(FILE)
            failing(FileError.NotFound) { file.isHidden() }
        }
    }

    context("making read-only on Windows") {
        test("sets and clears the read-only attribute of DOS") {
            val directory = FakeDirectory()
            val windows = windowsDisk(directory)

            windows.file(FILE).setReadOnly(false)
            windows.file(FILE).setReadOnly(true)

            directory.dosChanges shouldContainExactly listOf(
                DosAttribute.ReadOnly to false,
                DosAttribute.ReadOnly to true,
            )
        }
    }
})
