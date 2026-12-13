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
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val NAME: String = "a"
private const val REFUSAL: String = "refused"

class ConfinedTest : FunSpec({
    context("checking names") {
        test("refuses a rooted path that is not absolute") {
            val rooted = FilePath.parse("\\a", PathStyle.Windows)

            Confined.namesOf(rooted).errorOrNull() shouldBe FileError.ConfinementBreach
        }

        test("refuses a path relative to a drive") {
            val drive = FilePath.parse("C:a", PathStyle.Windows)

            Confined.namesOf(drive).errorOrNull() shouldBe FileError.ConfinementBreach
        }
    }

    context("descending") {
        test("hands the root itself to an empty list of names") {
            val root = FakeDirectory()

            Confined
                .descended(root, names = emptyList()) { directory -> Raw.Ok(directory === root) }
                .valueOrNull() shouldBe true
        }

        test("stops at the first directory that does not open") {
            val root = FakeDirectory(opened = FileError.NotFound.failed())
            val reached = ArrayList<DirectoryHandle>()

            val descended = Confined.descended(root, names = listOf(NAME)) { directory ->
                reached.add(directory)
                Raw.Ok(directory)
            }

            descended.errorOrNull() shouldBe FileError.NotFound
            reached shouldBe emptyList()
        }

        test("passes on what the action throws") {
            shouldThrow<IllegalStateException> {
                Confined.descended<Unit>(FakeDirectory(), names = listOf(NAME)) { error(REFUSAL) }
            }
            shouldThrow<IllegalStateException> {
                Confined.descended<Unit>(FakeDirectory(), names = emptyList()) { error(REFUSAL) }
            }
        }
    }
})
