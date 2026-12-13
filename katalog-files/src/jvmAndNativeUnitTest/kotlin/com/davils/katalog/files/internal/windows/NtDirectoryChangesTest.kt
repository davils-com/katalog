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
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FakeDirectory
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.ReparsePoints
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.internal.windows.fixture.NtNode
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Instant

private const val CHILD: String = "child"
private const val SECOND: String = "b.txt"
private const val FILE: String = "a.txt"
private const val OTHER: String = "other"
private const val ABSENT: String = "missing"
private const val NT_DATA: String = """\??\C:\data"""
private const val NT_UNC: String = """\??\UNC\"""
private const val RELATIVE_FLAG_OFFSET: Int = 16
private const val SUBSTITUTE_OFFSET: Int = 20
private const val EPOCH_TICKS: Long = 116_444_736_000_000_000
private const val TICKS_PER_SECOND: Long = 10_000_000
private const val SECONDS: Long = 1_000
private const val BEFORE_1601: Long = -20_000_000_000
private const val OWNER_DIRECTORY: String = "D:P(A;OICI;FA;;;S-1-5-21-1-2-3-1001)(A;OICI;FA;;;SY)"

private fun isDirectoryLink(children: Map<String, NtNode>, name: String): Boolean {
    val link = children.getValue(name).shouldBeInstanceOf<NtNode.Link>()
    return link.isDirectory
}

class NtDirectoryChangesTest : FunSpec({
    context("creating directories") {
        test("creates a directory relative to the handle and closes it") {
            val fixture = NtFixture()

            fixture.handle.createDirectory(CHILD, permissions = null).ok()

            fixture.data.children
                .getValue(CHILD)
                .shouldBeInstanceOf<NtNode.Directory>()
            fixture.api.requests.single() shouldBe NtRequests.newDirectory.copy(
                objectAttributes = NtConstants.OBJ_CASE_INSENSITIVE or NtConstants.OBJ_DONT_REPARSE,
            )
            fixture.api.descriptors shouldContainExactly listOf("")
            fixture.api.openHandles shouldBe 1
        }

        test("passes an inheritable owner-only descriptor when permissions are given") {
            val fixture = NtFixture()

            fixture.handle.createDirectory(CHILD, PosixPermission.OWNER_ONLY_DIRECTORY).ok()

            fixture.api.descriptors shouldContainExactly listOf(OWNER_DIRECTORY)
        }

        test("refuses an existing entry and the directory itself") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()

            root.createDirectory(FILE, permissions = null) shouldFailWith FileError.AlreadyExists
            root.createDirectory(".", permissions = null) shouldFailWith FileError.AlreadyExists
        }
    }

    context("creating symbolic links") {
        test("writes a relative link to a file as a file link") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)

            fixture.handle.createSymbolicLink(name = "link", target = FILE).ok()

            val record = fixture.api.writtenRecords.single()
            record[RELATIVE_FLAG_OFFSET].toInt() shouldBe NtConstants.SYMLINK_FLAG_RELATIVE
            ReparsePoints.target(record, record.size).ok() shouldBe FILE
            val [_, disposition, options] = fixture.api.requests.last()
            options and NtConstants.FILE_NON_DIRECTORY_FILE shouldBe NtConstants.FILE_NON_DIRECTORY_FILE
            disposition shouldBe NtConstants.FILE_CREATE
            val link = fixture.data.children
                .getValue("link")
                .shouldBeInstanceOf<NtNode.Link>()
            link.target shouldBe FILE
            fixture.api.openHandles shouldBe 1
        }

        test("writes a link to a directory beneath the handle as a directory link") {
            val fixture = NtFixture()
            val child = fixture.api.directory(fixture.data, CHILD)
            fixture.api.directory(child, "inner")

            fixture.handle.createSymbolicLink(name = "link", target = """child\inner""").ok()

            val link = fixture.data.children
                .getValue("link")
                .shouldBeInstanceOf<NtNode.Link>()
            link.isDirectory shouldBe true
        }

        test("writes an absolute link with the name of the object manager, also for a share") {
            val fixture = NtFixture()
            val root = fixture.root()

            root.createSymbolicLink(name = "absolute", target = """C:\data""").ok()
            root.createSymbolicLink(name = "share", target = """\\server\share\a""").ok()

            val absolute = fixture.api.writtenRecords.first()
            val share = fixture.api.writtenRecords.last()
            absolute[RELATIVE_FLAG_OFFSET].toInt() shouldBe 0
            utf16(bytes = absolute, characters = NT_DATA.length) shouldBe NT_DATA
            utf16(bytes = share, characters = NT_UNC.length) shouldBe NT_UNC
            fixture.data.children
                .getValue("absolute")
                .shouldBeInstanceOf<NtNode.Link>()
                .isDirectory shouldBe true
            fixture.data.children
                .getValue("share")
                .shouldBeInstanceOf<NtNode.Link>()
                .isDirectory shouldBe false
            fixture.api.rootPaths.none { path -> path.contains("server") } shouldBe true
        }

        test("resolves a relative target against the directory of the link, also above it") {
            val fixture = NtFixture()
            fixture.api.directory(fixture.data, CHILD)
            fixture.api.directory(fixture.data, OTHER)
            val child = fixture.handle.openDirectory(CHILD, isFollowingLinks = false).ok()
            val root = fixture.root()

            child.createSymbolicLink(name = "up", target = """..\other""").ok()
            child.createSymbolicLink(name = ABSENT, target = """..\gone""").ok()
            root.createSymbolicLink(name = "gone", target = """C:\gone""").ok()

            val created = fixture.data.children
            val links = created.getValue(CHILD).shouldBeInstanceOf<NtNode.Directory>().children
            isDirectoryLink(links, "up") shouldBe true
            isDirectoryLink(links, ABSENT) shouldBe false
            isDirectoryLink(created, "gone") shouldBe false
        }

        test("writes a file link when the directory of the link has no final path") {
            val fixture = NtFixture()
            fixture.api.directory(fixture.data, OTHER)
            val root = fixture.root()
            fixture.api.fail("finalPath", NtErrors.ERROR_ACCESS_DENIED)

            root.createSymbolicLink(name = "up", target = OTHER).ok()

            isDirectoryLink(fixture.data.children, "up") shouldBe false
        }

        test("refuses a target that is no path, rooted without a drive, empty or too long") {
            val fixture = NtFixture()
            val root = fixture.root()

            root.createSymbolicLink(name = "link", target = "a\u0000b") shouldFailWith FileError.InvalidPath
            root.createSymbolicLink(name = "link", target = "\\rooted") shouldFailWith FileError.InvalidPath
            root.createSymbolicLink(name = "link", target = "") shouldFailWith FileError.InvalidPath
            root.createSymbolicLink(
                name = "link",
                target = "a".repeat(NtConstants.REPARSE_SIZE),
            ) shouldFailWith FileError.InvalidPath
            fixture.api.requests.none { request -> request.disposition == NtConstants.FILE_CREATE } shouldBe true
        }

        test("deletes the half-created entry when the record cannot be written") {
            val fixture = NtFixture()
            val root = fixture.root()
            fixture.api.fail("writeReparse", NtErrors.ERROR_PRIVILEGE_NOT_HELD)

            root.createSymbolicLink(name = "link", target = FILE) shouldFailWith FileError.AccessDenied

            fixture.data.children shouldNotContainKey "link"
            fixture.api.openHandles shouldBe 1
        }

        test("refuses an existing name and the directory itself") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()

            root.createSymbolicLink(name = FILE, target = "b") shouldFailWith FileError.AlreadyExists
            root.createSymbolicLink(name = ".", target = "b") shouldFailWith FileError.AlreadyExists
        }
    }

    context("creating hard links") {
        test("links an existing file under a second name") {
            val fixture = NtFixture()
            val file = fixture.api.file(fixture.data, FILE)
            val root = fixture.root()

            root.createLink(SECOND, root, FILE).ok()

            fixture.data.children.getValue(SECOND) shouldBe file
            root.attributes(SECOND, isFollowingLinks = false).ok().linkCount shouldBe 2L
            fixture.api.openHandles shouldBe 1
        }

        test("refuses a source of another backend, a missing source and an existing name") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()

            root.createLink(SECOND, FakeDirectory(), FILE) shouldFailWith FileError.CrossDevice
            root.createLink(SECOND, root, ABSENT) shouldFailWith FileError.NotFound
            root.createLink(FILE, root, FILE) shouldFailWith FileError.AlreadyExists
        }
    }

    context("deleting") {
        test("deletes a file and an empty directory") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.api.directory(fixture.data, CHILD)
            val root = fixture.root()

            root.delete(FILE, isDirectory = false).ok()
            root.delete(CHILD, isDirectory = true).ok()

            fixture.data.children shouldBe emptyMap()
            fixture.api.openHandles shouldBe 1
        }

        test("removes a link to a directory and a junction, never what they point to") {
            val fixture = NtFixture()
            val real = fixture.api.directory(fixture.data, "real")
            fixture.api.file(real, "kept.txt")
            fixture.api.link(parent = fixture.data, name = "link", target = "real", isDirectory = true)
            fixture.api.link(
                parent = fixture.data,
                name = "junction",
                target = "C:\\data\\real",
                tag = NtConstants.TAG_MOUNT_POINT,
                isDirectory = true,
            )
            val root = fixture.root()

            root.delete("link", isDirectory = false).ok()
            root.delete("junction", isDirectory = false).ok()

            fixture.data.children.keys shouldContainExactly setOf("real")
            real.children shouldContainKey "kept.txt"
        }

        test("refuses a full directory, a mismatched kind, a read-only file and the directory itself") {
            val fixture = NtFixture()
            val full = fixture.api.directory(fixture.data, "full")
            fixture.api.file(full, FILE)
            fixture.api.file(fixture.data, FILE)
            fixture.api.file(fixture.data, "locked.txt").attributes = NtConstants.ATTRIBUTE_READONLY
            val root = fixture.root()

            root.delete("full", isDirectory = true) shouldFailWith FileError.NotEmpty
            root.delete("full", isDirectory = false) shouldFailWith FileError.IsDirectory
            root.delete(FILE, isDirectory = true) shouldFailWith FileError.NotDirectory
            root.delete("locked.txt", isDirectory = false) shouldFailWith FileError.AccessDenied
            root.delete(".", isDirectory = true) shouldFailWith FileError.InvalidPath
            fixture.api.openHandles shouldBe 1
        }
    }

    context("renaming") {
        test("moves an entry into another directory") {
            val fixture = NtFixture()
            val file = fixture.api.file(fixture.data, FILE)
            val other = fixture.api.directory(fixture.data, OTHER)
            val root = fixture.root()
            val target = root.openDirectory(OTHER, isFollowingLinks = false).ok()

            root.rename(name = FILE, target = target, targetName = SECOND, isReplacing = false).ok()

            other.children.getValue(SECOND) shouldBe file
            fixture.data.children shouldNotContainKey FILE
        }

        test("replaces an existing entry only when asked to") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.api.file(fixture.data, SECOND)
            val root = fixture.root()

            root.rename(
                name = FILE,
                target = root,
                targetName = SECOND,
                isReplacing = false,
            ) shouldFailWith FileError.AlreadyExists
            root.rename(name = FILE, target = root, targetName = SECOND, isReplacing = true).ok()

            fixture.data.children.keys shouldContainExactly setOf(SECOND)
        }

        test("refuses a target of another backend, a closed target and a hostile target name") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()
            val closed = fixture.root()
            closed.close()

            root.rename(
                name = FILE,
                target = FakeDirectory(),
                targetName = SECOND,
                isReplacing = false,
            ) shouldFailWith FileError.CrossDevice
            root.rename(
                name = FILE,
                target = closed,
                targetName = SECOND,
                isReplacing = false,
            ) shouldFailWith FileError.Closed
            root.rename(
                name = FILE,
                target = root,
                targetName = "..",
                isReplacing = false,
            ) shouldFailWith FileError.InvalidPath
            root.rename(
                name = ".",
                target = root,
                targetName = SECOND,
                isReplacing = false,
            ) shouldFailWith FileError.InvalidPath
            fixture.data.children.keys shouldContainExactly setOf(FILE)
        }
    }

    context("changing times") {
        test("writes the given times and keeps the others") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val time = Instant.fromEpochSeconds(SECONDS)
            val change = TimesChange(lastModified = time, lastAccess = null, creation = null)

            fixture.handle.setTimes(FILE, change, isFollowingLinks = false).ok()

            val expected = EPOCH_TICKS + SECONDS * TICKS_PER_SECOND
            fixture.api.basics.single() shouldBe (NtTimes(creation = 0, lastAccess = 0, lastWrite = expected) to 0)
            fixture.api.requests
                .last()
                .options and NtConstants.FILE_OPEN_REPARSE_POINT shouldBe
                NtConstants.FILE_OPEN_REPARSE_POINT
        }

        test("refuses a time before 1601") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val change = TimesChange(
                lastModified = null,
                lastAccess = Instant.fromEpochSeconds(BEFORE_1601),
                creation = null,
            )

            fixture.handle.setTimes(FILE, change, isFollowingLinks = true) shouldFailWith FileError.Unsupported
            fixture.api.basics shouldBe emptyList()
        }
    }

    context("changing attributes of DOS") {
        test("sets and clears a bit, passing the normal attribute when nothing is left") {
            val fixture = NtFixture()
            val file = fixture.api.file(fixture.data, FILE)
            val root = fixture.root()

            hidden(root, isEnabled = true).ok()
            file.attributes shouldBe NtConstants.ATTRIBUTE_HIDDEN
            hidden(root, isEnabled = false).ok()

            file.attributes shouldBe 0
            fixture.api.basics.map { basic -> basic.second } shouldContainExactly
                listOf(NtConstants.ATTRIBUTE_HIDDEN, NtConstants.ATTRIBUTE_NORMAL)
        }
    }

    context("changing owners and permissions") {
        test("accepts no change of an existing entry, its own owner included, and refuses every other") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()

            root.setOwner(name = FILE, owner = null, group = null, isFollowingLinks = false).ok()
            root.setOwner(name = FILE, owner = fixture.api.sid, group = null, isFollowingLinks = false).ok()
            root.setOwner(name = FILE, owner = null, group = "staff", isFollowingLinks = false) shouldFailWith
                FileError.Unsupported
            root.setOwner(name = FILE, owner = "ada", group = null, isFollowingLinks = false) shouldFailWith
                FileError.Unsupported
            root.setOwner(name = ABSENT, owner = null, group = null, isFollowingLinks = false) shouldFailWith
                FileError.NotFound
            root.setPermissions(FILE, PosixPermission.OWNER_ONLY_FILE, isFollowingLinks = false) shouldFailWith
                FileError.Unsupported
            root.sync() shouldFailWith FileError.Unsupported
        }
    }
})

private fun utf16(bytes: ByteArray, characters: Int): String {
    val end = SUBSTITUTE_OFFSET + characters * Char.SIZE_BYTES
    val range = bytes.copyOfRange(fromIndex = SUBSTITUTE_OFFSET, toIndex = end) + ByteArray(Char.SIZE_BYTES)
    return checkNotNull(NtRecords.text(range, characters.toLong()))
}

private fun hidden(root: DirectoryHandle, isEnabled: Boolean): Raw<Unit> = root.setDosAttribute(
    name = FILE,
    attribute = DosAttribute.Hidden,
    isEnabled = isEnabled,
    isFollowingLinks = true,
)
