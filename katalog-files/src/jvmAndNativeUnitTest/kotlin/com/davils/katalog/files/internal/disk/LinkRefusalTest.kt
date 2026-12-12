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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val NAME: String = "entry"
private val REFUSED: Raw<Unit> = FileError.AccessDenied.failed()
private val LINK: FakeDirectory = FakeDirectory(found = Raw.Ok(attributesOf(type = FileType.SymbolicLink)))

private fun classifiedError(opened: Raw<Unit>, parent: DirectoryHandle, isFollowingLinks: Boolean): FileError? {
    val classified = LinkRefusal.classified(
        opened = opened,
        parent = parent,
        name = NAME,
        isFollowingLinks = isFollowingLinks,
    )
    return classified.errorOrNull()
}

class LinkRefusalTest : FunSpec({
    context("classifying a refused open") {
        test("names a refused link a loop") {
            classifiedError(opened = REFUSED, parent = LINK, isFollowingLinks = false) shouldBe
                FileError.LinkLoop
        }

        test("keeps the failure of an entry that is no link") {
            val file = FakeDirectory(found = Raw.Ok(attributesOf()))

            classifiedError(opened = REFUSED, parent = file, isFollowingLinks = false) shouldBe
                FileError.AccessDenied
        }

        test("keeps the failure of an entry it cannot read") {
            classifiedError(opened = REFUSED, parent = FakeDirectory(), isFollowingLinks = false) shouldBe
                FileError.AccessDenied
        }

        test("keeps a missing entry and a followed link") {
            val missing = FileError.NotFound.failed()

            classifiedError(opened = missing, parent = LINK, isFollowingLinks = false) shouldBe
                FileError.NotFound
            classifiedError(opened = REFUSED, parent = LINK, isFollowingLinks = true) shouldBe
                FileError.AccessDenied
        }
    }
})
