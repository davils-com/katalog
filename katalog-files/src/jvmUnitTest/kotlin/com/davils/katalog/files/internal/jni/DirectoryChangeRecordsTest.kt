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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.WatchEvent
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import java.nio.ByteBuffer

private const val HEADER: Int = 12
private const val ALIGNMENT: Int = 4
private const val ACTION: Int = 4
private const val NAME_LENGTH: Int = 8
private const val ADDED: Int = 1
private const val REMOVED: Int = 2
private const val MODIFIED: Int = 3
private const val RENAMED_OLD: Int = 4
private const val RENAMED_NEW: Int = 5
private const val UNKNOWN: Int = 9
private const val MISALIGNED: Int = 6
private const val TOO_LONG: Int = 1_000
private const val CUT: Int = 4
private const val NAME: String = "a"

private val root = FilePath.parse("""C:\w""", PathStyle.Windows)

private fun changes(vararg records: Pair<Int, String>): Pair<ByteBuffer, Int> {
    val sizes = records.map { [_, name] ->
        (HEADER + name.length * Char.SIZE_BYTES + ALIGNMENT - 1) / ALIGNMENT * ALIGNMENT
    }
    val buffer = DirectBytes.allocated(sizes.sum().coerceAtLeast(1))
    var position = 0
    records.forEachIndexed { index, [action, name] ->
        val isLast = index == records.lastIndex
        buffer.putInt(position, sizes[index].takeUnless { isLast } ?: 0)
        buffer.putInt(position + ACTION, action)
        buffer.putInt(position + NAME_LENGTH, name.length * Char.SIZE_BYTES)
        name.forEachIndexed { offset, character ->
            buffer.putChar(position + HEADER + offset * Char.SIZE_BYTES, character)
        }
        position += sizes[index]
    }
    return buffer to position
}

class DirectoryChangeRecordsTest : FunSpec({
    context("decoding the change records of a directory") {
        test("names the change of every action") {
            val [buffer, length] = changes(
                ADDED to NAME,
                REMOVED to "b",
                MODIFIED to "c",
                RENAMED_OLD to "old",
                RENAMED_NEW to "new",
            )

            DirectoryChangeRecords(root, isRecursive = false).decode(buffer, length) shouldContainExactly listOf(
                WatchEvent.Created(root.resolve(NAME)),
                WatchEvent.Deleted(root.resolve("b")),
                WatchEvent.Modified(root.resolve("c")),
                WatchEvent.Moved(from = root.resolve("old"), path = root.resolve("new")),
            )
        }

        test("keeps the halves of a rename that are not paired") {
            val [buffer, length] = changes(
                RENAMED_NEW to "new",
                RENAMED_OLD to "old",
                ADDED to NAME,
                RENAMED_OLD to "last",
            )

            DirectoryChangeRecords(root, isRecursive = false).decode(buffer, length) shouldContainExactly listOf(
                WatchEvent.Created(root.resolve("new")),
                WatchEvent.Deleted(root.resolve("old")),
                WatchEvent.Created(root.resolve(NAME)),
                WatchEvent.Deleted(root.resolve("last")),
            )
        }

        test("pairs no rename with a name it cannot use") {
            val [buffer, length] = changes(RENAMED_OLD to """..\x""", RENAMED_NEW to "new", RENAMED_OLD to "old")

            DirectoryChangeRecords(root, isRecursive = false).decode(buffer, length) shouldContainExactly listOf(
                WatchEvent.Created(root.resolve("new")),
                WatchEvent.Deleted(root.resolve("old")),
            )
        }

        test("pairs no rename whose other half lies outside a flat watch") {
            val [buffer, length] = changes(RENAMED_OLD to """sub\old""", RENAMED_NEW to "new")

            DirectoryChangeRecords(root, isRecursive = false).decode(buffer, length) shouldContainExactly listOf(
                WatchEvent.Created(root.resolve("new")),
            )
        }

        test("reports nested entries only to a recursive watch and skips unusable names") {
            val [buffer, length] = changes(ADDED to """sub\b""", ADDED to """..\x""", ADDED to "")

            DirectoryChangeRecords(root, isRecursive = true).decode(buffer, length) shouldContainExactly listOf(
                WatchEvent.Created(root.resolve("sub").resolve("b")),
            )
            DirectoryChangeRecords(root, isRecursive = false).decode(buffer, length) shouldContainExactly emptyList()
        }

        test("reports an overflow for an unknown action or a broken record") {
            val overflow = listOf(WatchEvent.Overflow(root))
            val records = DirectoryChangeRecords(root, isRecursive = false)
            val [unknown, unknownLength] = changes(UNKNOWN to NAME)
            val [broken, brokenLength] = changes(ADDED to NAME, ADDED to "b")
            broken.putInt(0, MISALIGNED)
            val [long, longLength] = changes(ADDED to NAME)
            long.putInt(NAME_LENGTH, TOO_LONG)

            records.decode(unknown, unknownLength) shouldContainExactly overflow
            records.decode(broken, brokenLength) shouldContainExactly overflow
            records.decode(long, longLength) shouldContainExactly overflow
            records.decode(long, CUT) shouldContainExactly overflow
            records.decode(long, 0) shouldContainExactly emptyList()
        }
    }
})
