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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileError
import com.davils.katalog.files.file
import com.davils.katalog.files.files
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.scratch
import com.davils.katalog.files.toNioPath
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.FileSystem
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

private const val ENTRY: String = "entry"

private fun <T> zipped(directory: Path, block: (FileSystem) -> T): T {
    val archive = directory.resolve("archive.zip")
    return FileSystems.newFileSystem(archive, mapOf("create" to "true")).use { zip ->
        Files.createFile(zip.getPath(ENTRY))
        block(zip)
    }
}

class JdkViewsTest : FunSpec({
    val files = files()

    context("changing the owner") {
        test("changes nothing when neither owner nor group is named") {
            files.scratch { directory ->
                val path = file(directory.resolve(ENTRY)).toNioPath()

                val views = JdkViews(directory.toNioPath())
                val owned = views.owned(target = path, owner = null, group = null, isFollowingLinks = true)

                owned.errorOrNull() shouldBe null
            }
        }
    }

    context("a file system without POSIX attributes") {
        test("reads the attributes of DOS") {
            files.scratch { directory ->
                zipped(directory.toNioPath()) { zip ->
                    val views = JdkViews(zip.getPath("/"))

                    views.isPosix shouldBe false
                    shouldThrow<UnsupportedOperationException> {
                        views.read(
                            zip.getPath(ENTRY),
                            isFollowingLinks = true,
                        )
                    }
                }
            }
        }

        test("refuses an attribute of DOS the file system does not keep") {
            files.scratch { directory ->
                zipped(directory.toNioPath()) { zip ->
                    val zipDirectory = JdkDirectory(stream = null, path = zip.getPath("/"))

                    val changed = zipDirectory.setDosAttribute(
                        name = ENTRY,
                        attribute = DosAttribute.Hidden,
                        isEnabled = true,
                        isFollowingLinks = true,
                    )

                    changed.errorOrNull() shouldBe FileError.Unsupported
                }
            }
        }
    }

    context("a directory without a secure stream") {
        test("fails to list a missing directory") {
            files.scratch { directory ->
                val missing = JdkDirectory(stream = null, path = directory.toNioPath().resolve(ENTRY))

                missing.names(limit = 1).errorOrNull() shouldBe FileError.NotFound
            }
        }
    }
})
