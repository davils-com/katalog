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

package com.davils.katalog.web.internal

import com.davils.katalog.web.WebLimits
import com.davils.katalog.web.internal.fixture.FakeDirectory
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val SETTINGS: String = "settings"
private const val FILE: String = "ui.yaml"

private val notFound: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.NotFound)
private val invalidName: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.InvalidName)

class OpfsPathsTest : FunSpec({
    context("a directory") {
        test("is created along the path when asked") {
            val root = FakeDirectory()

            val found = OpfsPaths.directoryAt(root = root, names = listOf(SETTINGS, "ui"), create = true)

            found.valueOrNull()?.name shouldBe "ui"
            val settings = root.directories.getValue(SETTINGS)
            settings.directories.keys shouldContainExactly setOf("ui")
        }

        test("is the root for an empty path") {
            val root = FakeDirectory()

            OpfsPaths.directoryAt(root = root, names = emptyList(), create = false).valueOrNull() shouldBe root
        }

        test("is not found without creating") {
            OpfsPaths.directoryAt(root = FakeDirectory(), names = listOf(SETTINGS), create = false) shouldBe notFound
        }

        test("refuses an invalid name before it touches a directory") {
            val root = FakeDirectory()

            OpfsPaths.directoryAt(root = root, names = listOf(SETTINGS, ".."), create = true) shouldBe invalidName
            root.lookups shouldBe 0
            root.directories.shouldBeEmpty()
        }

        test("accepts the deepest path and refuses one deeper") {
            val deepest = List(WebLimits.MAX_DEPTH) { SETTINGS }
            val root = FakeDirectory()

            OpfsPaths.directoryAt(root = root, names = deepest, create = true).valueOrNull()?.name shouldBe SETTINGS
            OpfsPaths.directoryAt(root = root, names = deepest + SETTINGS, create = true) shouldBe invalidName
        }
    }

    context("a file") {
        test("is created below its directories") {
            val root = FakeDirectory()

            OpfsPaths.fileAt(root = root, names = listOf(SETTINGS, FILE), create = true).valueOrNull()?.name shouldBe
                FILE
            val settings = root.directories.getValue(SETTINGS)
            settings.files.keys shouldContainExactly setOf(FILE)
        }

        test("refuses an empty path and an invalid name before creating its directories") {
            val root = FakeDirectory()

            OpfsPaths.fileAt(root = root, names = emptyList(), create = true) shouldBe invalidName
            OpfsPaths.fileAt(root = root, names = listOf(SETTINGS, "a/b"), create = true) shouldBe invalidName
            root.directories.shouldBeEmpty()
        }

        test("is not found in a missing directory") {
            OpfsPaths.fileAt(root = FakeDirectory(), names = listOf(SETTINGS, FILE), create = false) shouldBe notFound
        }
    }

    context("a listing") {
        test("keeps the valid names and counts the others as refused") {
            val directory = FakeDirectory().apply {
                listing = OpfsListing(
                    entries = listOf(OpfsEntry(FILE, OpfsEntryKind.File), OpfsEntry("a/b", OpfsEntryKind.File)),
                    hasMore = false,
                    refused = 1,
                )
            }

            OpfsPaths.listed(directory) shouldBe BrowserResult.Ok(
                OpfsListing(entries = listOf(OpfsEntry(FILE, OpfsEntryKind.File)), hasMore = false, refused = 2),
            )
        }

        test("is refused when the directory holds more entries than the limit") {
            val directory = FakeDirectory().apply {
                listing = OpfsListing(entries = emptyList(), hasMore = true, refused = 0)
            }

            OpfsPaths.listed(directory) shouldBe BrowserResult.Failed(BrowserFailure.TooLarge)
        }

        test("shows what a directory holds") {
            val root = FakeDirectory()
            OpfsPaths.fileAt(root = root, names = listOf(SETTINGS, FILE), create = true)

            OpfsPaths.listed(root).valueOrNull()?.entries shouldContainExactly
                listOf(OpfsEntry(SETTINGS, OpfsEntryKind.Directory))
            root.remove(name = SETTINGS, recursive = true) shouldBe BrowserResult.Ok(Unit)
            root.remove(name = SETTINGS, recursive = true) shouldBe notFound
        }
    }
})
