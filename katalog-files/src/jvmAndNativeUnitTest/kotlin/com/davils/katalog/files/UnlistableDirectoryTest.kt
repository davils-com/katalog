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

package com.davils.katalog.files

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

private const val FILE_NAME: String = "a.txt"
private const val LINK_NAME: String = "link"
private const val CLOSED: String = "closed"
private const val ROOT_USER: String = "root"

private suspend fun Disk.unlistable(block: suspend (DiskDirectory) -> Unit) {
    scratch { directory ->
        val closed = directory.created(CLOSED)
        closed.written(FILE_NAME)
        closed.link(LINK_NAME).create(closed.file(FILE_NAME).path)
        closed.created(LINK_NAME + CLOSED).written(FILE_NAME)
        val isRestricted = style == PathStyle.Posix && closed.info().owner != ROOT_USER
        if (isRestricted) withoutListing(closed, block)
    }
}

private suspend fun withoutListing(closed: DiskDirectory, block: suspend (DiskDirectory) -> Unit) {
    val restored = disk().directory(closed.path)
    closed.setPermissions(permissions("-wx--x--x"))
    try {
        block(closed)
    } finally {
        withContext(NonCancellable) { restored.setPermissions(permissions("rwx------")) }
    }
}

class UnlistableDirectoryTest : FunSpec({
    onEveryBackend { disk ->
        context("a directory that may be entered but not listed") {
            test("tells what is known about its entries") {
                disk.unlistable { closed ->
                    val file = closed.file(FILE_NAME)

                    file.exists() shouldBe true
                    file.size() shouldBe file.info().size
                    file.access().isWritable shouldBe true
                    closed.file("missing").exists() shouldBe false
                    closed.link(LINK_NAME).target() shouldBe file.path
                    failing(FileError.AccessDenied) { closed.list() }
                }
            }

            test("lets its files be read in every way") {
                disk.unlistable { closed ->
                    val file = closed.file(FILE_NAME)

                    file.readText() shouldBe CONTENT
                    file.read { source -> source.readByteArray() }.decodeToString() shouldBe CONTENT
                    file.lines().toList() shouldBe listOf(CONTENT)
                    val channel = file.open()
                    channel.close()
                }
            }

            test("lets a directory below it be walked and copied") {
                disk.unlistable { closed ->
                    val below = closed.directory(LINK_NAME + CLOSED)
                    val walked = below.walk().toList()
                    walked.map { found -> "${found.relativePath}" } shouldBe listOf("", FILE_NAME)
                    val parent = checkNotNull(closed.parent)
                    val copy = parent.directory("copy")

                    below.copyTo(copy)
                    copy.file(FILE_NAME).readText() shouldBe CONTENT
                }
            }

            test("refuses a durable write before anything is written") {
                disk.unlistable { closed ->
                    val file = closed.file("new.txt")

                    failing(FileError.AccessDenied) { file.write(CONTENT) }
                    file.exists() shouldBe false
                }
            }
        }
    }
})
