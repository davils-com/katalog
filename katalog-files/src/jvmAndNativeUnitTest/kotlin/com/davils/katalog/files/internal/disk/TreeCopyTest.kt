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
import com.davils.katalog.files.DiskFile
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.OTHER_CONTENT
import com.davils.katalog.files.created
import com.davils.katalog.files.disk
import com.davils.katalog.files.exists
import com.davils.katalog.files.failing
import com.davils.katalog.files.readText
import com.davils.katalog.files.scratch
import com.davils.katalog.files.syncTo
import com.davils.katalog.files.write
import com.davils.katalog.files.written
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val SOURCE_NAME: String = "source.txt"
private const val TARGET_NAME: String = "target.txt"

private val crossDevice: Alteration = Alteration(
    rename = { name, renamed -> FileError.CrossDevice.failed().takeIf { name == SOURCE_NAME } ?: renamed() },
)

private val undeletableSource: Alteration = Alteration(
    rename = crossDevice.rename,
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

class TreeCopyTest : FunSpec({
    val local = disk()

    context("moving to another device") {
        test("copies the entry and deletes the source") {
            local.scratch { directory ->
                val disk = altered(crossDevice)
                val source = disk.file(directory.written(SOURCE_NAME).path)
                val target = disk.file(directory.file(TARGET_NAME).path)

                source.moveTo(target) { allowCopy() }

                target.readText() shouldBe CONTENT
                source.exists() shouldBe false
            }
        }

        test("replaces an existing target when asked") {
            local.scratch { directory ->
                val disk = altered(crossDevice)
                val source = disk.file(directory.written(SOURCE_NAME).path)
                val target = disk.file(directory.written(TARGET_NAME, text = OTHER_CONTENT).path)

                source.moveTo(target) {
                    overwrite()
                    allowCopy()
                }

                target.readText() shouldBe CONTENT
            }
        }

        test("refuses a move that would copy unless allowed") {
            local.scratch { directory ->
                val disk = altered(crossDevice)
                val source = disk.file(directory.written(SOURCE_NAME).path)

                failing(FileError.CrossDevice) { source.moveTo(disk.file(directory.file(TARGET_NAME).path)) }
                source.exists() shouldBe true
            }
        }

        test("removes the copy when the source cannot be deleted") {
            local.scratch { directory ->
                val disk = altered(undeletableSource)
                val source = disk.file(directory.written(SOURCE_NAME).path)
                val target = disk.file(directory.file(TARGET_NAME).path)

                failing(FileError.AccessDenied) { source.moveTo(target) { allowCopy() } }
                target.exists() shouldBe false
                source.exists() shouldBe true
            }
        }
    }

    context("copying") {
        test("refuses an entry that is neither a file, a directory nor a link") {
            local.scratch { directory ->
                val disk = altered(otherSource)
                val source = disk.file(directory.written(SOURCE_NAME).path)
                val tree = disk.directory(directory.created("tree").path)
                val inside = disk.directory(directory.path)
                inside.file("tree/$SOURCE_NAME").write(CONTENT)

                failing(FileError.Unsupported) { source.copyTo(disk.file(directory.file(TARGET_NAME).path)) }
                val resolved = disk.entry(source.path).resolve()
                resolved.shouldBeInstanceOf<DiskFile>()
                failing(FileError.Unsupported) { tree.copyTo(disk.directory(directory.directory("copy").path)) }
                failing(FileError.Unsupported) { tree.syncTo(disk.directory(directory.directory("mirror").path)) }
            }
        }

        test("keeps the times of an entry without permissions") {
            local.scratch { directory ->
                val disk = altered(withoutPermissions)
                val source = disk.file(directory.written(SOURCE_NAME).path)
                val target = disk.file(directory.file(TARGET_NAME).path)

                source.copyTo(target) { keepAttributes() }

                target.readText() shouldBe CONTENT
            }
        }
    }
})
