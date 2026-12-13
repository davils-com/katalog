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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FilePermission
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.info
import com.davils.katalog.files.permissions
import com.davils.katalog.files.setPermissions
import com.davils.katalog.files.write
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.scratch
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val CONTENT: String = "content"
private const val TARGET: String = "elsewhere"
private const val OWNER_READ_WRITE: Int = 0x180
private const val OWNER_READ: Int = 0x100

class ProviderConversionsTest : FunSpec({
    context("attributes") {
        test("carry the size of a file only, hide dotted names and mark what the owner cannot write") {
            scratch { directory ->
                val hidden = directory.file(".hidden")
                hidden.write(CONTENT)
                val link = directory.link("link")
                link.create(FilePath.parse(TARGET, directory.path.style))

                val file = ProviderConversions.attributesOf(hidden.info(), name = ".hidden", linkTarget = null)
                val linked = ProviderConversions.attributesOf(link.info(), name = "link", linkTarget = TARGET)
                val root = ProviderConversions.attributesOf(directory.info(), name = null, linkTarget = null)

                file.kind shouldBe FileKind.File
                file.size shouldBe CONTENT.length.toLong()
                file.isHidden shouldBe true
                file.isReadOnly shouldBe false
                linked.kind shouldBe FileKind.SymbolicLink
                linked.size shouldBe 0L
                linked.isHidden shouldBe false
                linked.linkTarget shouldBe TARGET
                root.kind shouldBe FileKind.Directory
                root.size shouldBe 0L
                root.isHidden shouldBe false
            }
        }

        test("read the permission bits of POSIX") {
            scratch { directory ->
                val file = directory.file("a")
                file.write(CONTENT)
                if (isPosix) file.setPermissions(permissions(OWNER_READ))

                val attributes = ProviderConversions.attributesOf(file.info(), name = "a", linkTarget = null)

                attributes.isReadOnly shouldBe isPosix
            }
        }
    }

    context("permissions") {
        test("become a mode and lose every write bit when read only") {
            val readWrite = FilePermissions.of(listOf(FilePermission.OwnerRead, FilePermission.OwnerWrite))
            val readOnly = FilePermissions.of(
                listOf(FilePermission.OwnerRead, FilePermission.OwnerWrite, FilePermission.ReadOnly),
            )

            ProviderConversions.modeOf(readWrite) shouldBe OWNER_READ_WRITE
            ProviderConversions.modeOf(readOnly) shouldBe OWNER_READ
        }

        test("of Windows grant the owner what the read-only attribute leaves and executing a directory") {
            val writable = ProviderConversions.windowsPermissionsOf(isReadOnly = false, isDirectory = true)
            val readOnly = ProviderConversions.windowsPermissionsOf(isReadOnly = true, isDirectory = false)

            writable shouldBe FilePermissions.of(
                listOf(FilePermission.OwnerRead, FilePermission.OwnerWrite, FilePermission.OwnerExecute),
            )
            readOnly shouldBe FilePermissions.of(listOf(FilePermission.OwnerRead))
        }
    }
})
