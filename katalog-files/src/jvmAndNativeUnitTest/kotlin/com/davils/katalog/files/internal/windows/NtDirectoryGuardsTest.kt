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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileError
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.Codepoint
import io.kotest.property.arbitrary.az
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val FILE: String = "a.txt"
private const val SECOND: String = "b.txt"
private const val NAME_LENGTH: Int = 8
private val HOSTILE_NAMES: List<String> = listOf("a:stream", "..", "a\\b", "a/b", "a\u0000b", "a\u0001b", "", "CON")
private val KEPT: TimesChange = TimesChange(lastModified = null, lastAccess = null, creation = null)

private fun everyCall(directory: DirectoryHandle, name: String, other: DirectoryHandle): List<Raw<*>> = listOf(
    directory.attributes(name, isFollowingLinks = false),
    directory.openDirectory(name, isFollowingLinks = false),
    directory.openFile(name, OpenRequest.read(isFollowingLinks = false)),
    directory.readSymbolicLink(name),
    directory.access(name, AccessMode.Read),
    directory.setTimes(name, KEPT, isFollowingLinks = false),
    directory.setOwner(name = name, owner = null, group = null, isFollowingLinks = false),
    directory.setDosAttribute(name = name, attribute = DosAttribute.Hidden, isEnabled = true, isFollowingLinks = false),
    directory.createDirectory(name, permissions = null),
    directory.createSymbolicLink(name = name, target = "target"),
    directory.createLink(name, other, FILE),
    directory.createLink(SECOND, other, name),
    directory.delete(name, isDirectory = false),
    directory.rename(name = name, target = other, targetName = SECOND, isReplacing = false),
    directory.rename(name = FILE, target = other, targetName = name, isReplacing = false),
)

class NtDirectoryGuardsTest : FunSpec({
    context("refusing names") {
        test("refuses every name that is no single component before it asks the system") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()

            HOSTILE_NAMES.forEach { name ->
                everyCall(root, name, root).forEach { call -> call shouldFailWith FileError.InvalidPath }
            }

            fixture.api.openedNames.none { name -> name in HOSTILE_NAMES } shouldBe true
            fixture.data.children.keys shouldBe setOf(FILE)
        }

        test("never hands a name with a separator, a stream or a control character to the system") {
            val fixture = NtFixture()
            val root = fixture.root()
            val forbidden = Arb.element('\\', '/', ':', '\u0000', '\u0007', '\u001F')
            val part = Arb.string(minSize = 0, maxSize = NAME_LENGTH, codepoints = Codepoint.az())
            val hostile = Arb.bind(part, forbidden, part) { prefix, character, suffix -> "$prefix$character$suffix" }

            checkAll(hostile) { name ->
                root.openFile(name, OpenRequest.read(isFollowingLinks = true)) shouldFailWith FileError.InvalidPath
            }
            fixture.api.openedNames shouldBe emptyList()
        }
    }

    context("closing") {
        test("closes the handle exactly once and refuses every call after it") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()
            val other = fixture.root()

            root.close()
            root.close()

            fixture.api.closes.size shouldBe 1
            val calls = everyCall(root, FILE, other) +
                listOf(
                    root.attributes(),
                    root.names(limit = 1),
                    root.setPermissions(FILE, PosixPermission.OWNER_ONLY_FILE, isFollowingLinks = false),
                    root.sync(),
                    root.createSymbolicLink(name = "link", target = "a\u0000b"),
                    root.openFile(FILE, OpenRequest.createNew(PosixPermission.OWNER_ONLY_FILE)),
                    other.createLink(SECOND, root, FILE),
                )
            calls.forEach { call -> call shouldFailWith FileError.Closed }
            other.attributes().ok().isDirectory shouldBe true
        }
    }
})
