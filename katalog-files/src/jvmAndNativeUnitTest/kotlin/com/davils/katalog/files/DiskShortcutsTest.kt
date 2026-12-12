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
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

class DiskShortcutsTest : FunSpec({
    onEveryBackend { disk ->
        context("one-off calls on the disk") {
            test("write, append, read and inspect a file") {
                disk.scratch { directory ->
                    val path = directory.file("a.txt").path
                    val nested = directory.file("x/b.bin").path

                    disk.write(path, CONTENT)
                    disk.append(path, "\nmore")
                    disk.write(nested, CONTENT.encodeToByteArray()) { createParents() }

                    disk.readText(path) shouldBe "$CONTENT\nmore"
                    disk.readLines(path) shouldContainExactly listOf(CONTENT, "more")
                    disk.readBytes(nested).decodeToString() shouldBe CONTENT
                    disk.readTextOrNull(directory.file("missing").path) shouldBe null
                    disk.exists(path) shouldBe true
                    disk.info(path).isFile shouldBe true
                    disk.infoOrNull(path)?.size shouldBe disk.info(path).size
                }
            }

            test("copy, move, list and delete entries") {
                disk.scratch { directory ->
                    val source = directory.written("a")
                    val copy = directory.file("b").path
                    val moved = directory.file("c").path

                    disk.copy(from = source.path, to = copy)
                    disk.copy(from = source.path, to = copy) { overwrite() }
                    disk.move(from = copy, to = moved)
                    disk.move(from = source.path, to = moved) { overwrite() }

                    disk.list(directory.path).map { entry -> entry.name } shouldContainExactly listOf("c")
                    disk.delete(moved)
                    disk.exists(moved) shouldBe false
                    disk.ensureDirectory(directory.directory("d/e").path).exists() shouldBe true
                    disk.deleteRecursively(directory.directory("d").path) shouldBe 2
                    disk.deleteIfExists(directory.directory("d").path) shouldBe false
                }
            }
        }
    }
})
