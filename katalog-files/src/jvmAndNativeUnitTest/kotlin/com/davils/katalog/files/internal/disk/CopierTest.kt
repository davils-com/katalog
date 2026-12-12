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

import com.davils.katalog.files.CONTENT
import com.davils.katalog.files.CopyOption
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.MoveOption
import com.davils.katalog.files.OTHER_CONTENT
import com.davils.katalog.files.copy
import com.davils.katalog.files.exists
import com.davils.katalog.files.file
import com.davils.katalog.files.files
import com.davils.katalog.files.getOrThrow
import com.davils.katalog.files.move
import com.davils.katalog.files.readText
import com.davils.katalog.files.scratch
import com.davils.katalog.files.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val SOURCE_NAME: String = "source.txt"
private const val TARGET_NAME: String = "target.txt"

private val crossDevice: Alteration = Alteration(rename = { _, _ -> FileError.CrossDevice.failed() })

private val undeletableSource: Alteration = Alteration(
    rename = { _, _ -> FileError.CrossDevice.failed() },
    delete = { name, deleted -> FileError.AccessDenied.failed().takeIf { name == SOURCE_NAME } ?: deleted() },
)

private val otherSource: Alteration = Alteration(
    attributes = { name, found ->
        val other = found.map { attributes -> attributes.altered(type = FileType.Other) }
        other.takeIf { name == SOURCE_NAME } ?: found
    },
)

private val withoutPermissions: Alteration = Alteration(
    attributes = { _, found -> found.map { attributes -> attributes.altered(permissions = null) } },
)

class CopierTest : FunSpec({
    val files = files()

    context("moving to another device") {
        test("copies the entry and deletes the source") {
            files.scratch { directory ->
                val source = file(directory.resolve(SOURCE_NAME))
                val target = directory.resolve(TARGET_NAME)

                val disk = altered(crossDevice)
                disk.move(source, target).getOrThrow()

                readText(target).getOrThrow() shouldBe CONTENT
                exists(source).getOrThrow() shouldBe false
            }
        }

        test("replaces an existing target when asked") {
            files.scratch { directory ->
                val source = file(directory.resolve(SOURCE_NAME))
                val target = file(directory.resolve(TARGET_NAME), OTHER_CONTENT)

                val disk = altered(crossDevice)
                disk.move(source, target, setOf(MoveOption.ReplaceExisting)).getOrThrow()

                readText(target).getOrThrow() shouldBe CONTENT
            }
        }

        test("refuses an atomic move") {
            files.scratch { directory ->
                val source = file(directory.resolve(SOURCE_NAME))
                val target = directory.resolve(TARGET_NAME)

                altered(crossDevice).move(source, target, setOf(MoveOption.AtomicMove)) shouldFailWith
                    FileError.CrossDevice
                exists(source).getOrThrow() shouldBe true
            }
        }

        test("removes the copy when the source cannot be deleted") {
            files.scratch { directory ->
                val source = file(directory.resolve(SOURCE_NAME))
                val target = directory.resolve(TARGET_NAME)

                altered(undeletableSource).move(source, target) shouldFailWith FileError.AccessDenied
                exists(target).getOrThrow() shouldBe false
                exists(source).getOrThrow() shouldBe true
            }
        }
    }

    context("copying") {
        test("refuses an entry that is neither a file, a directory nor a link") {
            files.scratch { directory ->
                val source = file(directory.resolve(SOURCE_NAME))
                val target = directory.resolve(TARGET_NAME)

                altered(otherSource).copy(source, target) shouldFailWith FileError.Unsupported
            }
        }

        test("keeps the times of an entry without permissions") {
            files.scratch { directory ->
                val source = file(directory.resolve(SOURCE_NAME))
                val target = directory.resolve(TARGET_NAME)

                val disk = altered(withoutPermissions)
                disk.copy(source, target, setOf(CopyOption.CopyAttributes)).getOrThrow()

                readText(target).getOrThrow() shouldBe CONTENT
            }
        }
    }
})
