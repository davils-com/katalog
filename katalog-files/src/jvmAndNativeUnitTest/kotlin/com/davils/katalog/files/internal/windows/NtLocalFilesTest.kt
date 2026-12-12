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

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.LocalFiles
import com.davils.katalog.files.OpenOption
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.appendText
import com.davils.katalog.files.createDirectory
import com.davils.katalog.files.createLink
import com.davils.katalog.files.createSymbolicLink
import com.davils.katalog.files.delete
import com.davils.katalog.files.deleteRecursively
import com.davils.katalog.files.files
import com.davils.katalog.files.getOrThrow
import com.davils.katalog.files.internal.windows.fixture.FakeNtApi
import com.davils.katalog.files.internal.windows.fixture.NtBackend
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.isHidden
import com.davils.katalog.files.isSameFile
import com.davils.katalog.files.list
import com.davils.katalog.files.move
import com.davils.katalog.files.open
import com.davils.katalog.files.readSymbolicLink
import com.davils.katalog.files.readText
import com.davils.katalog.files.realPath
import com.davils.katalog.files.setDosAttribute
import com.davils.katalog.files.shouldFailWith
import com.davils.katalog.files.writeText
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val SECOND: String = "b.txt"
private const val FILE_NAME: String = "a.txt"
private const val TEXT: String = "content"
private const val MORE: String = "more"
private const val ENTRIES: Int = 3

private fun windows(text: String): FilePath = FilePath.parse(text, PathStyle.Windows)

private val DATA: FilePath = windows("C:\\data")
private val FILE: FilePath = windows("C:\\data\\a.txt")

class NtLocalFilesTest : FunSpec({
    val configuration = files().configuration

    fun windowsFiles(api: FakeNtApi): LocalFiles = LocalFiles(configuration = configuration, backend = NtBackend(api))

    context("content") {
        test("writes, appends and reads a file through the confined handles") {
            val fixture = NtFixture()
            val files = windowsFiles(fixture.api)

            files.writeText(FILE, TEXT).getOrThrow()
            files.appendText(FILE, MORE).getOrThrow()

            files.readText(FILE).getOrThrow() shouldBe TEXT + MORE
            fixture.api.openHandles shouldBe 0
        }

        test("reports a missing file") {
            windowsFiles(NtFixture().api).readText(FILE) shouldFailWith FileError.NotFound
        }
    }

    context("entries") {
        test("creates, lists, moves and deletes entries") {
            val fixture = NtFixture()
            val files = windowsFiles(fixture.api)
            val child = DATA.resolve("child")
            val moved = DATA.resolve(SECOND)

            files.createDirectory(child).getOrThrow()
            files.writeText(FILE, TEXT).getOrThrow()
            files.list(DATA).getOrThrow() shouldContainExactly listOf(FILE, child)
            files.move(source = FILE, target = moved).getOrThrow()
            files.delete(moved).getOrThrow()

            files.list(DATA).getOrThrow() shouldContainExactly listOf(child)
            fixture.api.openHandles shouldBe 0
        }

        test("deletes a tree without following a link out of it") {
            val fixture = NtFixture()
            val outside = fixture.api.directory(fixture.api.root, "outside")
            fixture.api.file(outside, "kept.txt")
            val tree = fixture.api.directory(fixture.data, "tree")
            fixture.api.file(tree, FILE_NAME)
            fixture.api.link(parent = tree, name = "escape", target = "C:\\outside", isDirectory = true)
            val files = windowsFiles(fixture.api)

            files.deleteRecursively(DATA.resolve("tree")).getOrThrow() shouldBe ENTRIES

            fixture.data.children shouldBe emptyMap()
            outside.children.keys shouldContainExactly setOf("kept.txt")
        }
    }

    context("links") {
        test("creates and reads a symbolic link and resolves the real path through it") {
            val fixture = NtFixture()
            val files = windowsFiles(fixture.api)
            val link = DATA.resolve("link")
            files.writeText(FILE, TEXT).getOrThrow()

            files.createSymbolicLink(link, windows(FILE_NAME)).getOrThrow()

            val target = files.readSymbolicLink(link).getOrThrow()
            target.toString() shouldBe FILE_NAME
            files.realPath(link).getOrThrow() shouldBe FILE
        }

        test("creates a hard link to the same file") {
            val fixture = NtFixture()
            val files = windowsFiles(fixture.api)
            val second = DATA.resolve(SECOND)
            files.writeText(FILE, TEXT).getOrThrow()

            files.createLink(link = second, existing = FILE).getOrThrow()

            files.isSameFile(FILE, second).getOrThrow() shouldBe true
        }
    }

    context("attributes of DOS") {
        test("hides a file") {
            val fixture = NtFixture()
            val files = windowsFiles(fixture.api)
            files.writeText(FILE, TEXT).getOrThrow()

            files.setDosAttribute(FILE, DosAttribute.Hidden, isEnabled = true).getOrThrow()

            files.isHidden(FILE).getOrThrow() shouldBe true
        }
    }

    context("locks") {
        test("refuses a conflicting lock of a second channel") {
            val fixture = NtFixture()
            val files = windowsFiles(fixture.api)
            files.writeText(FILE, TEXT).getOrThrow()
            val options = setOf(OpenOption.Read, OpenOption.Write)
            val first = files.open(FILE, options).getOrThrow()
            val second = files.open(FILE, options).getOrThrow()

            val lock = checkNotNull(first.tryLock().getOrThrow())
            second.tryLock(isShared = true).getOrThrow() shouldBe null
            lock.release().getOrThrow()

            second.tryLock(isShared = true).getOrThrow() shouldNotBe null
            first.close()
            second.close()
            fixture.api.openHandles shouldBe 0
        }
    }
})
