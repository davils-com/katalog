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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.Disk
import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.append
import com.davils.katalog.files.create
import com.davils.katalog.files.delete
import com.davils.katalog.files.deleteRecursively
import com.davils.katalog.files.disk
import com.davils.katalog.files.failing
import com.davils.katalog.files.internal.windows.fixture.FakeNtApi
import com.davils.katalog.files.internal.windows.fixture.NtBackend
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.isHidden
import com.davils.katalog.files.isSameAs
import com.davils.katalog.files.list
import com.davils.katalog.files.readText
import com.davils.katalog.files.realPath
import com.davils.katalog.files.setDosAttribute
import com.davils.katalog.files.write
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

private const val SECOND: String = "b.txt"
private const val FILE_NAME: String = "a.txt"
private const val TEXT: String = "content"
private const val MORE: String = "more"
private const val ENTRIES: Int = 3

private fun windows(text: String): FilePath = FilePath.parse(text, PathStyle.Windows)

private val DATA: FilePath = windows("C:\\data")
private val FILE: FilePath = windows("C:\\data\\a.txt")

class NtLocalFilesTest : FunSpec({
    val configuration = disk().configuration

    fun windowsDisk(api: FakeNtApi): Disk = Disk(configuration = configuration, backend = NtBackend(api))

    context("content") {
        test("writes, appends and reads a file through the confined handles") {
            val fixture = NtFixture()
            val disk = windowsDisk(fixture.api)
            val file = disk.file(FILE)

            file.write(TEXT)
            file.append(MORE)

            file.readText() shouldBe TEXT + MORE
            fixture.api.openHandles shouldBe 0
        }

        test("reports a missing file") {
            val missing = windowsDisk(NtFixture().api).file(FILE)
            failing(FileError.NotFound) { missing.readText() }
        }
    }

    context("entries") {
        test("creates, lists, moves and deletes entries") {
            val fixture = NtFixture()
            val disk = windowsDisk(fixture.api)
            val data = disk.directory(DATA)
            val child = data.directory("child")

            child.create()
            data.file(FILE_NAME).write(TEXT)
            data.list().map { entry -> entry.path } shouldContainExactly listOf(FILE, child.path)
            val moved = data.file(FILE_NAME).moveTo(data.file(SECOND))
            moved.delete()

            data.list().map { entry -> entry.path } shouldContainExactly listOf(child.path)
            fixture.api.openHandles shouldBe 0
        }

        test("deletes a tree without following a link out of it") {
            val fixture = NtFixture()
            val outside = fixture.api.directory(fixture.api.root, "outside")
            fixture.api.file(outside, "kept.txt")
            val tree = fixture.api.directory(fixture.data, "tree")
            fixture.api.file(tree, FILE_NAME)
            fixture.api.link(parent = tree, name = "escape", target = "C:\\outside", isDirectory = true)
            val disk = windowsDisk(fixture.api)

            disk.directory(DATA.resolve("tree")).deleteRecursively() shouldBe ENTRIES

            fixture.data.children shouldBe emptyMap()
            outside.children.keys shouldContainExactly setOf("kept.txt")
        }
    }

    context("links") {
        test("creates and reads a symbolic link and resolves the real path through it") {
            val fixture = NtFixture()
            val disk = windowsDisk(fixture.api)
            disk.file(FILE).write(TEXT)

            val link = disk.link(DATA.resolve("link")).create(windows(FILE_NAME))

            link.target().toString() shouldBe FILE_NAME
            disk.file(link.path).realPath() shouldBe FILE
        }

        test("creates a hard link to the same file") {
            val fixture = NtFixture()
            val disk = windowsDisk(fixture.api)
            val file = disk.file(FILE)
            file.write(TEXT)

            val second = file.hardLinkTo(disk.file(DATA.resolve(SECOND)))

            file.isSameAs(second).shouldBeTrue()
        }
    }

    context("attributes of DOS") {
        test("hides a file") {
            val fixture = NtFixture()
            val file = windowsDisk(fixture.api).file(FILE)
            file.write(TEXT)

            file.setDosAttribute(DosAttribute.Hidden, enabled = true)

            file.isHidden().shouldBeTrue()
        }
    }

    context("locks") {
        test("refuses a conflicting lock of a second channel") {
            val fixture = NtFixture()
            val file = windowsDisk(fixture.api).file(FILE)
            file.write(TEXT)
            val first = file.open {
                read()
                write()
            }
            val second = file.open {
                read()
                write()
            }

            val lock = first.tryLock().shouldNotBeNull()
            second.tryLock(shared = true).shouldBeNull()
            lock.release()

            second.tryLock(shared = true).shouldNotBeNull()
            first.close()
            second.close()
            fixture.api.openHandles shouldBe 0
        }
    }
})
