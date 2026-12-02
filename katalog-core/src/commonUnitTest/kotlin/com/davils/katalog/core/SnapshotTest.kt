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

package com.davils.katalog.core

import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Path
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val ENTRIES: Int = 4
private const val NODES: Int = ENTRIES + FileSystemLimits.MAX_MOUNTS + 2
private const val FILES: Int = 3
private const val SLACK: Int = 8

private fun tree(): List<String> {
    val first = List(FILES) { index -> "x$index" }
    val second = first.flatMap { parent -> List(FILES) { index -> "$parent/y$index" } }
    return buildList {
        addAll(first)
        addAll(second)
        second.flatMapTo(this) { parent -> List(FILES) { index -> "$parent/z$index" } }
    }
}

private const val DIR_A_MD: String = "dir/a.md"
private const val TARGET: String = "target"
private const val TARGET_OLD_MD: String = "target/old.md"

class SnapshotTest : FunSpec({
    coroutineTestScope = true

    context("the bound of the snapshot") {
        test("drops what was read least recently and keeps it from being reported as new") {
            val provider = memoryProvider()
            val directories = tree()
            val leaves = directories.filter { directory -> "/z" in directory }
            leaves.forEach { directory ->
                repeat(FILES) { file -> provider.put(path = "$directory/f$file", text = "x") }
            }
            usingFiles(block = {
                mount(MEMORY) {
                    this.provider = provider
                    isWatched = false
                }
                limits { maxEntries = ENTRIES }
                maxSnapshotNodes = NODES
            }) { files ->
                files.list(Path.root(MEMORY)).getOrThrow()
                directories.forEach { directory -> files.list(memory(directory)).getOrThrow() }
                files.snapshot.size shouldBeLessThanOrEqual NODES + SLACK
                val first = files.refresh(memory(leaves.first())).getOrThrow()
                first.events.filterIsInstance<FileEvent.Created>() shouldBe emptyList()
                files.snapshot.version shouldNotBe 0L
                files.snapshot.toString() shouldBe
                    "FileSnapshot(version=${files.snapshot.version}, size=${files.snapshot.size})"
            }
        }
    }

    context("an entry") {
        test("knows that its node was dropped even after the node was used again") {
            usingFiles { files ->
                files.writeText(memory("a.md"), "x")
                files.list(Path.root(MEMORY))
                val old = files.entry(memory("a.md")).getOrThrow()
                files.delete(memory("a.md")).getOrThrow()
                old.isValid shouldBe false
                old.children() shouldBe null
                files.writeText(memory("b.md"), "y")
                old.isValid shouldBe false
                files.snapshot.find(memory("b.md"))?.isValid shouldBe true
                files.snapshot.find(memory("a.md")) shouldBe null
            }
        }

        test("goes stale when its content changes") {
            usingFiles { files ->
                files.writeText(memory("a.md"), "x")
                files.list(Path.root(MEMORY))
                val old = files.snapshot.find(memory("a.md"))
                files.writeText(memory("a.md"), "longer")
                old?.isValid shouldBe false
                files.snapshot.find(memory("a.md"))?.modificationStamp shouldNotBe old?.modificationStamp
            }
        }

        test("is found under the case sensitivity of its mount") {
            usingFiles(
                block = {
                    mount(MEMORY) {
                        this.provider = memoryProvider()
                        caseSensitivity = CaseSensitivity.Insensitive
                    }
                },
            ) { files ->
                files.writeText(memory("Readme.md"), "x")
                files.list(Path.root(MEMORY))
                files.snapshot.find(memory("README.MD"))?.name shouldBe "Readme.md"
            }
        }
    }

    context("moves") {
        test("relocate an entry in the snapshot") {
            usingFiles { files ->
                files.writeText(memory(DIR_A_MD), "x")
                files.writeText(memory(TARGET_OLD_MD), "y")
                files.list(Path.root(MEMORY))
                files.list(memory("dir"))
                files.list(memory(TARGET))
                val moved = files.move(
                    source = memory(DIR_A_MD),
                    target = memory(TARGET_OLD_MD),
                    isOverwriting = true,
                )
                moved.getOrThrow()
                files.snapshot.find(memory(TARGET_OLD_MD))?.run { attributes.size } shouldBe 1L
                files.snapshot.find(memory(DIR_A_MD)) shouldBe null
                files.move(source = memory(TARGET), target = memory("unlisted/target")).getOrThrow()
                files.snapshot.find(memory(TARGET)) shouldBe null
            }
        }
    }
})
