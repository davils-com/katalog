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

import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.created
import com.davils.katalog.files.disk
import com.davils.katalog.files.failing
import com.davils.katalog.files.scratch
import com.davils.katalog.files.walk
import com.davils.katalog.files.written
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.toList

private const val GONE: String = "gone"

private val withoutKeys: Alteration = Alteration(
    attributes = { _, found -> found.map { attributes -> attributes.altered(key = null) } },
)

private val vanishing: Alteration = Alteration(
    attributes = { name, found -> FileError.NotFound.failed().takeIf { name == GONE } ?: found },
)

private val unreadable: Alteration = Alteration(
    attributes = { name, found -> FileError.AccessDenied.failed().takeIf { name == GONE } ?: found },
)

class WalkerTest : FunSpec({
    val local = disk()

    context("walking a tree") {
        test("descends into directories without keys") {
            local.scratch { directory ->
                directory.created("sub").written("a.txt")

                val keyless = altered(withoutKeys).directory(directory.path)
                val entries = keyless.walk().toList()

                entries.map { entry -> entry.depth } shouldContainExactly listOf(0, 1, 2)
            }
        }

        test("refuses a link back to a directory on its branch by the backend when there are no keys") {
            local.scratch { directory ->
                val tree = directory.created("tree")
                tree.link("loop").create(tree.path)
                val asked = ArrayList<FilePath>()
                val comparing = Alteration(
                    attributes = withoutKeys.attributes,
                    sameFile = { first, second, _ ->
                        asked.add(second)
                        Raw.Ok(second.name == "loop" && first == tree.path)
                    },
                )

                val keyless = altered(comparing).directory(tree.path)

                failing(FileError.LinkLoop) { keyless.walk { followLinks = true }.toList() }
                asked.isEmpty() shouldBe false
                val unfollowed = altered(withoutKeys).directory(tree.path)
                unfollowed.walk().toList().size shouldBe 2
            }
        }

        test("skips an entry that vanished while the walk ran and passes on other failures") {
            local.scratch { directory ->
                directory.written(GONE)
                directory.written("kept")

                val skipping = altered(vanishing).directory(directory.path)
                val entries = skipping.walk().toList()

                entries.map { entry -> entry.relativePath.toString() } shouldContainExactly listOf("", "kept")
                val refused = altered(unreadable).directory(directory.path)
                failing(FileError.AccessDenied) { refused.walk().toList() }
            }
        }

        test("hands out the entries in batches and leaves out pruned ones with their subtree") {
            local.scratch { directory ->
                directory.created("a").written("x")
                directory.created("b").written("y")
                directory.written("c")
                val walker = Walker(
                    limits = DiskLimits.DEFAULT,
                    isFollowingLinks = false,
                    maxDepth = DiskLimits.DEFAULT_MAX_WALK_DEPTH,
                    isPruned = { relative, _ -> relative.name == "b" },
                    isSameDirectory = { _, _ -> false },
                )
                val start = FilePath.parse("", local.style)
                val parent = local.backend.openDirectory(directory.path.parent ?: directory.path)
                parent.shouldBeInstanceOf<Raw.Ok<DirectoryHandle>>()

                val first = walker.started(parent.value, directory.name, start)
                first.shouldBeInstanceOf<Raw.Ok<List<Walker.Visit>>>()
                first.value.single().depth shouldBe 0
                val second = walker.batch(size = 2)
                second.shouldBeInstanceOf<Raw.Ok<List<Walker.Visit>>>()
                second.value.map { visit -> visit.relative.toString() } shouldContainExactly
                    listOf("a", "a${local.style.separator}x")
                walker.isDone shouldBe false
                val rest = walker.batch(size = DiskLimits.DEFAULT_MAX_WALK_ENTRIES)
                rest.shouldBeInstanceOf<Raw.Ok<List<Walker.Visit>>>()
                rest.value.map { visit -> visit.relative.toString() } shouldContainExactly listOf("c")
                walker.isDone shouldBe true
                walker.close()
                parent.value.close()
            }
        }

        test("closes its open directories when closed early") {
            local.scratch { directory ->
                val inner = directory.created("a").created("b")
                inner.written("c")
                val walker = Walker(
                    limits = DiskLimits.DEFAULT,
                    isFollowingLinks = false,
                    maxDepth = DiskLimits.DEFAULT_MAX_WALK_DEPTH,
                    isPruned = { _, _ -> false },
                    isSameDirectory = { _, _ -> false },
                )
                val parent = local.backend.openDirectory(directory.path)
                parent.shouldBeInstanceOf<Raw.Ok<DirectoryHandle>>()

                walker.started(parent.value, "a", FilePath.parse("", local.style))
                walker.batch(size = 1)
                walker.isDone shouldBe false
                walker.close()
                walker.isDone shouldBe true
                parent.value.close()
            }
        }
    }
})
