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

package com.davils.katalog.core.internal.snapshot

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.path.CaseSensitivity
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Instant

private const val MANY: Int = 600
private val FILE: FileAttributes = FileAttributes(FileKind.File, 0L, Instant.fromEpochMilliseconds(0L))

private const val PICKED: Int = 42

class NodeTableTest : FunSpec({
    context("the node table") {
        test("grows past its first capacity and finds every child") {
            val table = NodeTable()
            val root = table.allocate(
                parent = NodeTable.NONE,
                name = "root",
                folding = CaseSensitivity.Insensitive,
                attributes = FILE,
                stamp = 1L,
            )
            val ids = List(MANY) { index ->
                table.allocate(
                    parent = root,
                    name = "N$index",
                    folding = CaseSensitivity.Sensitive,
                    attributes = FILE,
                    stamp = 1L,
                )
            }
            table.setChildren(root, ids.toIntArray())
            table.count shouldBe MANY + 1
            table.childNamed(root, "n$PICKED") shouldBe ids[PICKED]
            table.childNamed(root, "missing") shouldBe NodeTable.NONE
            table.childNamed(NodeTable.NONE, "n1") shouldBe NodeTable.NONE
            table.child(ids[0], "x") shouldBe NodeTable.NONE
        }

        test("recognises a reused node by its generation") {
            val table = NodeTable()
            val id = table.allocate(
                parent = NodeTable.NONE,
                name = "a",
                folding = CaseSensitivity.Sensitive,
                attributes = FILE,
                stamp = 1L,
            )
            val ref = table.ref(id)
            table.resolve(ref) shouldBe id
            table.release(id)
            table.resolve(ref) shouldBe NodeTable.NONE
            val reused = table.allocate(
                parent = NodeTable.NONE,
                name = "b",
                folding = CaseSensitivity.Sensitive,
                attributes = FILE,
                stamp = 1L,
            )
            reused shouldBe id
            table.resolve(ref) shouldBe NodeTable.NONE
            table.resolve(NodeRef.of(id = MANY, generation = 0)) shouldBe NodeTable.NONE
            table.isPresent(NodeTable.NONE) shouldBe false
            table.release(reused)
            table.isPresent(reused) shouldBe false
            NodeRef.NONE.id shouldBe 0
        }

        test("adds and removes children in order") {
            val table = NodeTable()
            val root = table.allocate(
                parent = NodeTable.NONE,
                name = "root",
                folding = CaseSensitivity.Sensitive,
                attributes = FILE,
                stamp = 1L,
            )
            val b = table.allocate(
                parent = root,
                name = "b",
                folding = CaseSensitivity.Sensitive,
                attributes = FILE,
                stamp = 1L,
            )
            val a = table.allocate(
                parent = root,
                name = "a",
                folding = CaseSensitivity.Sensitive,
                attributes = FILE,
                stamp = 1L,
            )
            table.addChild(parent = root, id = b)
            table.addChild(parent = root, id = a)
            table.childrenOf(root).toList() shouldBe listOf(a, b)
            table.removeChild(parent = root, id = a)
            table.removeChild(parent = a, id = b)
            table.childrenOf(root).toList() shouldBe listOf(b)
            table.setForgotten(root, Forgotten(listOf(Remembered("x", 1L, FILE))))
            table.forgottenCount shouldBe 1
            table.release(root)
            table.forgottenCount shouldBe 0
        }
    }

    context("the forgotten entries") {
        test("hand the entries below a name to that name") {
            val forgotten = Forgotten(
                listOf(Remembered("a", 1L, FILE), Remembered("a/b", 2L, FILE), Remembered("c", 3L, FILE)),
            )
            forgotten.recall("a")?.stamp shouldBe 1L
            forgotten.recall("z") shouldBe null
            forgotten.below("a")?.recall("b")?.stamp shouldBe 2L
            forgotten.below("c") shouldBe null
            Forgotten.key(parent = "", folded = "a") shouldBe "a"
            Forgotten.key(parent = "a", folded = "b") shouldBe "a/b"
        }
    }

    context("the comparison of attributes") {
        test("tells another kind apart from the same content") {
            val directory = FileAttributes(FileKind.Directory, 0L, Instant.fromEpochMilliseconds(0L))
            Comparison.hasSameContent(previous = FILE, current = directory) shouldBe false
            Comparison.hasSameContent(previous = FILE, current = FILE) shouldBe true
        }
    }
})
