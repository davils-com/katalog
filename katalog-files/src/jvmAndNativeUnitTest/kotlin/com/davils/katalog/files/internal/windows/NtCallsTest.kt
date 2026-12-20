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
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val FILE: String = "a.txt"
private const val LINK: String = "link"
private const val STRICT: Int = NtConstants.OBJ_CASE_INSENSITIVE or NtConstants.OBJ_DONT_REPARSE
private const val LENIENT: Int = NtConstants.OBJ_CASE_INSENSITIVE

class NtCallsTest : FunSpec({
    context("opening beneath a handle") {
        test("opens an entry without following it with every reparse point refused") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)

            fixture.handle.attributes(FILE, isFollowingLinks = false).ok()

            fixture.api.requests.map { request -> request.objectAttributes } shouldContainExactly listOf(STRICT)
        }

        test("falls back for good when the system refuses to stop at reparse points") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.api.link(parent = fixture.data, name = "link", target = FILE)
            fixture.api.isRefusingDontReparse = true
            val root = fixture.root()

            root.attributes(FILE, isFollowingLinks = false).ok().type shouldBe FileType.RegularFile
            root.attributes("link", isFollowingLinks = false).ok().type shouldBe FileType.SymbolicLink

            fixture.api.requests.map { request -> request.objectAttributes } shouldContainExactly
                listOf(STRICT, LENIENT, LENIENT)
        }

        test("still opens a link itself without the flag, never what it points to") {
            val fixture = NtFixture()
            fixture.api.directory(fixture.data, "real")
            fixture.api.link(parent = fixture.data, name = "link", target = "real", isDirectory = true)
            fixture.api.isRefusingDontReparse = true

            fixture.handle.openDirectory("link", isFollowingLinks = false) shouldFailWith FileError.LinkLoop
        }

        test("never retries an open that follows links") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()
            fixture.api.fail("openBeneath", NtErrors.ERROR_INVALID_PARAMETER)

            root.attributes(FILE, isFollowingLinks = true) shouldFailWith FileError.InvalidPath
            fixture.api.requests shouldBe emptyList()
        }

        test("passes on a failure of the second attempt") {
            val fixture = NtFixture()
            fixture.api.isRefusingDontReparse = true
            val root = fixture.root()
            fixture.api.fail("openBeneath", NtErrors.ERROR_ACCESS_DENIED, after = 1)

            root.openDirectory(FILE, isFollowingLinks = false) shouldFailWith FileError.AccessDenied
        }

        test("refuses an entry that turns into a link when the reparse points are refused") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.api.link(parent = fixture.data, name = "link", target = FILE)
            val calls = NtCalls(fixture.api)
            val root = fixture.api.openRoot("C:\\data", isSearching = false)
            val request = NtRequests.attributes(isFollowingLinks = true).copy(
                options = NtConstants.FILE_SYNCHRONOUS_IO_NONALERT,
            )

            calls.opened(parent = root, name = LINK, request = request, descriptor = "").ok()
            fixture.api.openBeneath(
                parent = root,
                name = LINK,
                request = request.copy(objectAttributes = STRICT),
                descriptor = "",
            ) shouldBe
                -NtErrors.ERROR_REPARSE_POINT_ENCOUNTERED.toLong()
        }
    }
})
