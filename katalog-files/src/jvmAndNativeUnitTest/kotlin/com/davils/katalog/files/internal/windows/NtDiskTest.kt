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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val FILE: String = "a.txt"
private const val MISSING: String = "C:\\missing"

private fun windows(text: String): FilePath = FilePath.parse(text, PathStyle.Windows)

class NtDiskTest : FunSpec({
    context("opening a directory by its path") {
        test("opens an absolute directory") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)

            val opened = fixture.disk.openDirectory(fixture.dataPath).ok()

            opened.names(limit = 1).ok() shouldContainExactly listOf(FILE)
        }

        test("follows links on the way, as the system does for a path") {
            val fixture = NtFixture()
            fixture.api.link(parent = fixture.api.root, name = "alias", target = "C:\\data", isDirectory = true)

            val opened = fixture.disk.openDirectory(windows("""C:\alias""")).ok()

            opened.attributes().ok().isDirectory shouldBe true
        }

        test("refuses a file and closes it") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)

            fixture.disk.openDirectory(windows("C:\\data\\a.txt")) shouldFailWith FileError.NotDirectory
            fixture.api.openHandles shouldBe 0
        }

        test("refuses a relative path and a path of POSIX without asking the system") {
            val fixture = NtFixture()
            fixture.api.fail("openRoot", NtErrors.ERROR_ACCESS_DENIED)

            fixture.disk.openDirectory(windows("data")) shouldFailWith FileError.InvalidPath
            fixture.disk.openDirectory(FilePath.parse("/data", PathStyle.Posix)) shouldFailWith FileError.InvalidPath
            fixture.disk.openDirectory(fixture.dataPath) shouldFailWith FileError.AccessDenied
        }

        test("passes on a missing directory and a failure to describe it") {
            val fixture = NtFixture()

            fixture.disk.openDirectory(windows(MISSING)) shouldFailWith FileError.NotFound
            fixture.api.fail("stat", NtErrors.ERROR_ACCESS_DENIED)
            fixture.disk.openDirectory(fixture.dataPath) shouldFailWith FileError.AccessDenied
            fixture.api.openHandles shouldBe 0
        }
    }

    context("searching a directory") {
        test("reaches the entries of a directory that may not be listed") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.data.deniedAccess = NtConstants.FILE_READ_DATA

            fixture.disk.openDirectory(fixture.dataPath) shouldFailWith FileError.AccessDenied
            val searched = fixture.disk.searchDirectory(fixture.dataPath).ok()
            searched.attributes(FILE, isFollowingLinks = false).ok().isRegularFile shouldBe true
            searched.names(limit = 1) shouldFailWith FileError.AccessDenied
            searched.close()
            fixture.api.openHandles shouldBe 0
        }

        test("opens a directory that may be listed once, and passes on that it is missing") {
            val fixture = NtFixture()

            val searched = fixture.disk.searchDirectory(fixture.dataPath).ok()
            searched.close()
            fixture.disk.searchDirectory(windows(MISSING)) shouldFailWith FileError.NotFound
            fixture.api.rootPaths.size shouldBe 2
            fixture.api.openHandles shouldBe 0
        }
    }

    context("resolving the real path") {
        test("returns the final path without its prefix and closes the handle") {
            val fixture = NtFixture()
            fixture.api.link(parent = fixture.api.root, name = "alias", target = "C:\\data", isDirectory = true)

            fixture.disk.realPath(windows("C:\\alias")).ok() shouldBe fixture.dataPath
            fixture.api.openHandles shouldBe 0
        }

        test("returns a share with its two backslashes") {
            val fixture = NtFixture()
            fixture.api.finalPathOverride = """\\?\UNC\server\share\a"""

            fixture.disk.realPath(fixture.dataPath).ok() shouldBe windows("""\\server\share\a""")
        }

        test("refuses a final path that is no path or does not fit") {
            val fixture = NtFixture()
            fixture.api.finalPathOverride = """\\?\C:\a""" + "\u0000b"

            fixture.disk.realPath(fixture.dataPath) shouldFailWith FileError.InvalidPath
            fixture.api.finalPathOverride = "C:\\" + "a".repeat(NtConstants.PATH_CHARACTERS)
            fixture.disk.realPath(fixture.dataPath) shouldFailWith FileError.Failed
            fixture.api.openHandles shouldBe 0
        }

        test("passes on a failure to read the final path or to open the path") {
            val fixture = NtFixture()
            fixture.api.fail("finalPath", NtErrors.ERROR_NOT_READY)

            fixture.disk.realPath(fixture.dataPath) shouldFailWith FileError.NotFound
            fixture.disk.realPath(windows(MISSING)) shouldFailWith FileError.NotFound
            fixture.api.openHandles shouldBe 0
        }
    }
})
