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

private const val MUST_SCAN: Int = 0x1
private const val ROOT_CHANGED: Int = 0x20
private const val CREATED: Int = 0x100
private const val REMOVED: Int = 0x200
private const val RENAMED: Int = 0x800
private const val MODIFIED: Int = 0x1000
private const val OWNER: Int = 0x4000

private const val ROOT: String = "/var/w"

private val root = FilePath.parse(ROOT, PathStyle.Posix)

private fun changes(isRecursive: Boolean, existing: Set<String> = emptySet()): FsEventsChanges = FsEventsChanges(
    root = root,
    realRoot = "/private/var/w/",
    isRecursive = isRecursive,
    exists = { path -> path.toString() in existing },
)

class FsEventsChangesTest : FunSpec({
    context("turning records into events") {
        test("names the change of every flag below the root and its real path") {
            val records = listOf(
                FsEventsRecord(flags = CREATED or MODIFIED, path = "$ROOT/a"),
                FsEventsRecord(flags = REMOVED, path = "/private/var/w/b"),
                FsEventsRecord(flags = OWNER, path = "$ROOT/c"),
            )

            changes(isRecursive = false).decode(records) shouldContainExactly listOf(
                WatchEvent.Created(root.resolve("a")),
                WatchEvent.Modified(root.resolve("a")),
                WatchEvent.Deleted(root.resolve("b")),
                WatchEvent.Modified(root.resolve("c")),
            )
        }

        test("tells the two sides of a rename by whether the entry still exists") {
            val records = listOf(
                FsEventsRecord(flags = RENAMED, path = "$ROOT/old"),
                FsEventsRecord(flags = RENAMED, path = "$ROOT/new"),
            )

            changes(isRecursive = false, existing = setOf("$ROOT/new")).decode(records) shouldContainExactly listOf(
                WatchEvent.Deleted(root.resolve("old")),
                WatchEvent.Created(root.resolve("new")),
            )
        }

        test("reports nested entries only to a recursive watch") {
            val records = listOf(
                FsEventsRecord(flags = CREATED, path = "$ROOT/sub/b"),
                FsEventsRecord(flags = CREATED, path = ROOT),
                FsEventsRecord(flags = CREATED, path = "$ROOT/../x"),
            )

            changes(isRecursive = true).decode(records) shouldContainExactly listOf(
                WatchEvent.Created(root.resolve("sub").resolve("b")),
                WatchEvent.Overflow(root),
            )
            changes(isRecursive = false).decode(records.take(2)) shouldContainExactly emptyList()
        }

        test("reports an overflow for dropped events, a changed root, a foreign path and a broken batch") {
            val overflow = listOf(WatchEvent.Overflow(root))
            val watched = changes(isRecursive = true)

            watched.decode(listOf(FsEventsRecord(flags = MUST_SCAN, path = ROOT))) shouldContainExactly overflow
            watched.decode(listOf(FsEventsRecord(flags = ROOT_CHANGED, path = "/var"))) shouldContainExactly overflow
            watched.decode(listOf(FsEventsRecord(flags = CREATED, path = "/var/wx"))) shouldContainExactly overflow
            watched.decode(null) shouldContainExactly overflow
        }
    }
})
