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
import com.davils.katalog.files.disk
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.scratch
import com.davils.katalog.files.toNioPath
import com.davils.katalog.files.written
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.FileSystem
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

private const val ENTRY: String = "entry"
private const val UNKNOWN: String = "no-such-principal-of-katalog"

private fun <T> zipped(directory: Path, isPosix: Boolean = false, block: (FileSystem) -> T): T {
    val archive = directory.resolve("archive.zip")
    val options = mapOf("create" to "true", "enablePosixFileAttributes" to isPosix.toString())
    return FileSystems.newFileSystem(archive, options).use { zip ->
        Files.createFile(zip.getPath(ENTRY))
        block(zip)
    }
}

class JdkViewsTest : FunSpec({
    val local = disk()

    context("changing the owner") {
        test("changes nothing when neither owner nor group is named") {
            local.scratch { directory ->
                val path = directory.written(ENTRY).path.toNioPath()

                val views = JdkViews(directory.path.toNioPath())
                val owned = views.owned(target = path, owner = null, group = null, isFollowingLinks = true)

                owned.errorOrNull() shouldBe null
            }
        }

        test("refuses an owner and a group the system does not know") {
            local.scratch { directory ->
                val path = directory.written(ENTRY).path.toNioPath()
                val views = JdkViews(directory.path.toNioPath())

                val owner = views.owned(target = path, owner = UNKNOWN, group = null, isFollowingLinks = true)
                val group = views.owned(target = path, owner = null, group = UNKNOWN, isFollowingLinks = true)

                owner.errorOrNull() shouldBe FileError.NotFound
                group.errorOrNull() shouldBe FileError.NotFound
            }
        }
    }

    context("a file system with POSIX attributes") {
        test("reads the attributes of POSIX") {
            local.scratch { directory ->
                zipped(directory.path.toNioPath(), isPosix = true) { zip ->
                    val views = JdkViews(zip.getPath("/"))

                    views.isPosix shouldBe true
                    views.read(zip.getPath(ENTRY), isFollowingLinks = true).isRegularFile shouldBe true
                }
            }
        }
    }

    context("a file system without POSIX attributes") {
        test("reads the attributes of DOS") {
            local.scratch { directory ->
                zipped(directory.path.toNioPath()) { zip ->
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
            local.scratch { directory ->
                zipped(directory.path.toNioPath()) { zip ->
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
            local.scratch { directory ->
                val missing = JdkDirectory(stream = null, path = directory.path.toNioPath().resolve(ENTRY))

                missing.names(limit = 1).errorOrNull() shouldBe FileError.NotFound
            }
        }
    }

    context("probing for a secure directory stream") {
        test("answers what the default file system hands out for the first directory that opens") {
            local.scratch { directory ->
                val opened = directory.path.toNioPath()
                val missing = opened.resolve(ENTRY)

                JdkViews.hasSecureStreams(listOf(missing, opened)) shouldBe JdkViews.isDefaultPosix
                JdkViews.isSecureStream(missing).errorOrNull() shouldBe FileError.NotFound
            }
        }

        test("answers no when no directory opens") {
            local.scratch { directory ->
                JdkViews.hasSecureStreams(emptyList()) shouldBe false
                JdkViews.hasSecureStreams(listOf(directory.path.toNioPath().resolve(ENTRY))) shouldBe false
            }
        }

        test("answers no for a file system without secure streams") {
            local.scratch { directory ->
                zipped(directory.path.toNioPath()) { zip -> JdkViews.hasSecureStreams(listOf(zip.getPath("/"))) }
                    .shouldBe(false)
            }
        }
    }
})
