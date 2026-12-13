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
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import com.davils.katalog.files.OpenOption
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith

private const val CHILD: String = "child"
private const val SECOND: String = "b.txt"
private const val FILE: String = "a.txt"
private const val REAL_PATH: String = """C:\data\real"""
private const val DEVICE: String = "device"
private const val DIRECTORY: String = "directory"
private const val INNER: String = "inner.txt"
private const val JUNCTION: String = "junction"
private const val MISSING: String = "missing"
private const val NEW: String = "new.txt"
private const val SECRET: String = "secret.txt"
private const val ROOT_KEY: String = "5eed:00000000000000000000000000000002"
private const val OPENS_FOR_TWO_CHECKS: Int = 4
private const val TEXT: String = "content"
private const val READ_LENGTH: Int = 16
private val READ: OpenRequest = OpenRequest.read(isFollowingLinks = true)
private val READ_NO_FOLLOW: OpenRequest = OpenRequest.read(isFollowingLinks = false)
private val CREATE: OpenRequest = OpenRequest.of(setOf(OpenOption.Write, OpenOption.Create), permissions = null)

class NtDirectoryEntriesTest : FunSpec({
    context("reading attributes") {
        test("describes the directory itself") {
            val fixture = NtFixture()

            val found = fixture.handle.attributes().ok()

            found.type shouldBe FileType.Directory
            found.key shouldBe FileKey(ROOT_KEY)
        }

        test("describes a file by its name, with its size, links, bits and times") {
            val fixture = NtFixture()
            val file = fixture.api.file(fixture.data, FILE, content = TEXT)
            file.attributes = NtConstants.ATTRIBUTE_HIDDEN or NtConstants.ATTRIBUTE_ARCHIVE

            val found = fixture.handle.attributes(FILE, isFollowingLinks = false).ok()

            found.type shouldBe FileType.RegularFile
            found.size shouldBe TEXT.length.toLong()
            found.linkCount shouldBe 1L
            found.dosAttributes shouldBe setOf(DosAttribute.Hidden, DosAttribute.Archive)
            found.lastModified shouldBe NtTicks.instantOf(file.lastWrite)
            found.permissions shouldBe null
            found.owner shouldBe fixture.api.sid
        }

        test("describes a file without its owner where the access list grants only its attributes") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE, content = TEXT).deniedAccess = NtConstants.READ_CONTROL

            val found = fixture.handle.attributes(FILE, isFollowingLinks = false).ok()

            found.size shouldBe TEXT.length.toLong()
            found.owner shouldBe null
            fixture.api.requests.map { request -> request.access } shouldContainExactly listOf(
                NtRequests.ownedAttributes(isFollowingLinks = false).access,
                NtRequests.attributes(isFollowingLinks = false).access,
            )
        }

        test("describes a file without its owner when the system cannot name it") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE, content = TEXT)
            fixture.api.fail("ownerSid", NtErrors.ERROR_NONE_MAPPED)

            val found = fixture.handle.attributes(FILE, isFollowingLinks = false).ok()

            found.owner shouldBe null
        }

        test("describes a link itself unless asked to follow it") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE, content = TEXT)
            fixture.api.link(parent = fixture.data, name = "link", target = FILE)
            val root = fixture.root()

            root.attributes("link", isFollowingLinks = false).ok().type shouldBe FileType.SymbolicLink
            root.attributes("link", isFollowingLinks = true).ok().type shouldBe FileType.RegularFile
        }

        test("takes a device for another kind of entry") {
            val fixture = NtFixture()
            fixture.api.device(fixture.data, DEVICE)

            fixture.handle
                .attributes(DEVICE, isFollowingLinks = false)
                .ok()
                .type shouldBe FileType.Other
        }

        test("leaves the key out when the identity cannot be read") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.api.fail("identify", NtErrors.ERROR_INVALID_FUNCTION)

            fixture.handle
                .attributes(FILE, isFollowingLinks = false)
                .ok()
                .key shouldBe null
        }

        test("passes on a failure to read the record and closes the entry") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()
            fixture.api.fail("stat", NtErrors.ERROR_ACCESS_DENIED)

            root.attributes(FILE, isFollowingLinks = false) shouldFailWith FileError.AccessDenied
            fixture.api.openHandles shouldBe 1
        }

        test("reports a missing entry") {
            NtFixture().handle.attributes(MISSING, isFollowingLinks = false) shouldFailWith FileError.NotFound
        }
    }

    context("opening directories") {
        test("opens a child directory relative to the handle") {
            val fixture = NtFixture()
            val child = fixture.api.directory(fixture.data, CHILD)
            fixture.api.file(child, INNER)

            val opened = fixture.handle.openDirectory(CHILD, isFollowingLinks = false).ok()

            opened.names(limit = READ_LENGTH).ok() shouldContainExactly listOf(INNER)
            fixture.api.openedNames shouldContainExactly listOf(CHILD)
        }

        test("opens the directory itself for a dot") {
            val fixture = NtFixture()

            val opened = fixture.handle.openDirectory(".", isFollowingLinks = false).ok()

            opened.attributes().ok().isDirectory shouldBe true
            fixture.api.openedNames shouldContainExactly listOf("")
        }

        test("never follows a link to a directory, a link to a file or a junction when not asked to") {
            val fixture = NtFixture()
            fixture.api.directory(fixture.data, "real")
            fixture.api.file(fixture.data, FILE)
            fixture.api.link(parent = fixture.data, name = DIRECTORY, target = "real", isDirectory = true)
            fixture.api.link(parent = fixture.data, name = "file", target = FILE)
            fixture.api.link(
                parent = fixture.data,
                name = JUNCTION,
                target = REAL_PATH,
                tag = NtConstants.TAG_MOUNT_POINT,
                isDirectory = true,
            )
            val root = fixture.root()
            val handles = fixture.api.openHandles

            root.openDirectory(DIRECTORY, isFollowingLinks = false) shouldFailWith FileError.LinkLoop
            root.openDirectory("file", isFollowingLinks = false) shouldFailWith FileError.LinkLoop
            root.openDirectory(JUNCTION, isFollowingLinks = false) shouldFailWith FileError.LinkLoop
            fixture.api.openHandles shouldBe handles
        }

        test("follows a link to a directory when asked to") {
            val fixture = NtFixture()
            val real = fixture.api.directory(fixture.data, "real")
            fixture.api.file(real, INNER)
            fixture.api.link(parent = fixture.data, name = DIRECTORY, target = "real", isDirectory = true)

            val opened = fixture.handle.openDirectory(DIRECTORY, isFollowingLinks = true).ok()

            opened.names(limit = READ_LENGTH).ok() shouldContainExactly listOf(INNER)
            val request = fixture.api.requests.single()
            request.options and NtConstants.FILE_OPEN_REPARSE_POINT shouldBe 0
            request.objectAttributes shouldBe NtConstants.OBJ_CASE_INSENSITIVE
        }

        test("refuses a file and a device as no directory") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.api.device(fixture.data, DEVICE)
            val root = fixture.root()

            root.openDirectory(FILE, isFollowingLinks = false) shouldFailWith FileError.NotDirectory
            root.openDirectory(DEVICE, isFollowingLinks = true) shouldFailWith FileError.NotDirectory
            fixture.api.openHandles shouldBe 1
        }

        test("reports a missing directory") {
            NtFixture().handle.openDirectory(MISSING, isFollowingLinks = false) shouldFailWith FileError.NotFound
        }
    }

    context("opening files") {
        test("reads a file") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE, content = TEXT)
            val target = ByteArray(READ_LENGTH)

            val file = fixture.handle.openFile(FILE, READ).ok()

            file.read(position = 0, target = target, offset = 0, length = READ_LENGTH).ok() shouldBe TEXT.length
            target.decodeToString(endIndex = TEXT.length) shouldBe TEXT
            file.close()
            fixture.api.openHandles shouldBe 1
        }

        test("creates a missing file and refuses an existing one when exclusive") {
            val fixture = NtFixture()
            val root = fixture.root()

            fixture.opened(NEW, CREATE).close()
            root.openFile(NEW, OpenRequest.createNew(permissions = null)) shouldFailWith FileError.AlreadyExists

            fixture.data.children.keys shouldContainExactly setOf(NEW)
            fixture.api.requests.map { request -> request.disposition } shouldContainExactly
                listOf(NtConstants.FILE_OPEN_IF, NtConstants.FILE_CREATE)
        }

        test("passes an owner-only descriptor of the user when it creates with permissions") {
            val fixture = NtFixture()
            val request = OpenRequest.createNew(PosixPermission.OWNER_ONLY_FILE)

            fixture.opened(SECRET, request).close()

            fixture.api.descriptors shouldContainExactly listOf("D:P(A;;FA;;;S-1-5-21-1-2-3-1001)(A;;FA;;;SY)")
            fixture.data.children
                .getValue(SECRET)
                .descriptor shouldStartWith "D:P"
        }

        test("refuses to create with permissions when the user cannot be named") {
            val fixture = NtFixture()
            fixture.api.sid = "not-a-sid"
            val request = OpenRequest.createNew(PosixPermission.OWNER_ONLY_FILE)
            val root = fixture.root()

            root.openFile(SECRET, request) shouldFailWith FileError.AccessDenied
            fixture.api.fail("currentUserSid", NtErrors.ERROR_NONE_MAPPED)
            root.openFile(SECRET, request) shouldFailWith FileError.NotFound
            fixture.data.children shouldBe emptyMap()
            fixture.api.requests.none { found -> found.disposition == NtConstants.FILE_CREATE } shouldBe true
        }

        test("never follows a link to a file or a directory when not asked to") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE, content = TEXT)
            fixture.api.directory(fixture.data, "real")
            fixture.api.link(parent = fixture.data, name = "file", target = FILE)
            fixture.api.link(parent = fixture.data, name = DIRECTORY, target = "real", isDirectory = true)
            val root = fixture.root()

            root.openFile("file", READ_NO_FOLLOW) shouldFailWith FileError.LinkLoop
            root.openFile(DIRECTORY, READ_NO_FOLLOW) shouldFailWith FileError.LinkLoop
            fixture.api.openHandles shouldBe 1
        }

        test("follows a link to a file when asked to") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE, content = TEXT)
            fixture.api.link(parent = fixture.data, name = "file", target = "C:\\data\\a.txt")

            val opened = fixture.opened("file", READ)

            opened.size().ok() shouldBe TEXT.length.toLong()
        }

        test("truncates an existing file when asked to") {
            val fixture = NtFixture()
            val file = fixture.api.file(fixture.data, FILE, content = TEXT)
            val request = OpenRequest.of(setOf(OpenOption.Write, OpenOption.Truncate), permissions = null)

            fixture.opened(FILE, request).close()

            file.content.size shouldBe 0
            fixture.api.truncations shouldContainExactly listOf(0L)
        }

        test("closes the file when it cannot truncate it") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE, content = TEXT)
            val request = OpenRequest.of(setOf(OpenOption.Write, OpenOption.Truncate), permissions = null)
            val root = fixture.root()
            fixture.api.fail("truncate", NtErrors.ERROR_DISK_FULL)

            root.openFile(FILE, request) shouldFailWith FileError.NoSpace
            fixture.api.openHandles shouldBe 1
        }

        test("reports a directory as such, also when the system only denies it") {
            val fixture = NtFixture()
            fixture.api.directory(fixture.data, CHILD)
            val root = fixture.root()

            root.openFile(CHILD, READ) shouldFailWith FileError.IsDirectory
            root.openFile(".", READ) shouldFailWith FileError.IsDirectory
            fixture.api.fail("openBeneath", NtErrors.ERROR_ACCESS_DENIED)
            root.openFile(CHILD, READ) shouldFailWith FileError.IsDirectory
        }

        test("passes on a denial of a file") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE).deniedAccess = NtConstants.FILE_READ_DATA

            fixture.handle.openFile(FILE, READ) shouldFailWith FileError.AccessDenied
        }

        test("writes through when the content must be synced") {
            val fixture = NtFixture()
            val request = OpenRequest.of(
                setOf(OpenOption.Write, OpenOption.Create, OpenOption.Sync),
                permissions = null,
            )

            fixture.opened(FILE, request).close()

            fixture.api.requests
                .single()
                .options and NtConstants.FILE_WRITE_THROUGH shouldBe
                NtConstants.FILE_WRITE_THROUGH
        }
    }

    context("listing") {
        test("lists the names without the dot entries") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, SECOND)
            fixture.api.directory(fixture.data, "a")

            fixture.handle.names(limit = READ_LENGTH).ok() shouldContainExactly listOf(SECOND, "a")
        }

        test("pages through a listing larger than one page") {
            val fixture = NtFixture()
            val names = (1..READ_LENGTH).map { index -> "entry-$index" }
            names.forEach { name -> fixture.api.file(fixture.data, name) }
            fixture.api.pageSize = 1

            fixture.handle.names(limit = READ_LENGTH).ok() shouldContainExactly names
        }

        test("accepts a listing at its limit and refuses one past it") {
            val fixture = NtFixture()
            repeat(READ_LENGTH) { index -> fixture.api.file(fixture.data, "entry-$index") }
            fixture.api.pageSize = 2
            val root = fixture.root()

            root.names(limit = READ_LENGTH).ok().size shouldBe READ_LENGTH
            root.names(limit = READ_LENGTH - 1) shouldFailWith FileError.LimitExceeded
        }

        test("passes on a failure to read a page") {
            val fixture = NtFixture()
            val root = fixture.root()
            fixture.api.fail("readDirectory", NtErrors.ERROR_ACCESS_DENIED)

            root.names(limit = READ_LENGTH) shouldFailWith FileError.AccessDenied
        }
    }

    context("checking access") {
        test("grants what the system grants") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)

            fixture.handle.access(FILE, AccessMode.Read).ok() shouldBe true
        }

        test("asks the system for writing a writable file and reading a read-only one") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            fixture.api.file(fixture.data, SECOND).attributes = NtConstants.ATTRIBUTE_READONLY
            val root = fixture.root()

            root.access(FILE, AccessMode.Write).ok() shouldBe true
            root.access(SECOND, AccessMode.Read).ok() shouldBe true
            fixture.api.requests.size shouldBe OPENS_FOR_TWO_CHECKS
        }

        test("denies writing a read-only file without asking the system") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE).attributes = NtConstants.ATTRIBUTE_READONLY

            fixture.handle.access(FILE, AccessMode.Write).ok() shouldBe false
            fixture.api.requests.size shouldBe 1
        }

        test("asks the system for a read-only directory") {
            val fixture = NtFixture()
            fixture.api.directory(fixture.data, CHILD).attributes = NtConstants.ATTRIBUTE_READONLY

            fixture.handle.access(CHILD, AccessMode.Write).ok() shouldBe true
            fixture.api.requests
                .last()
                .access shouldBe (NtConstants.FILE_WRITE_DATA or NtConstants.SYNCHRONIZE)
        }

        test("denies what the system denies") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE).deniedAccess = NtConstants.FILE_EXECUTE

            fixture.handle.access(FILE, AccessMode.Execute).ok() shouldBe false
        }

        test("passes on another failure of the system") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)
            val root = fixture.root()
            fixture.api.fail("openBeneath", NtErrors.ERROR_SHARING_VIOLATION, after = 1)

            root.access(FILE, AccessMode.Read) shouldFailWith FileError.Busy
            NtFixture().handle.access(MISSING, AccessMode.Read) shouldFailWith FileError.NotFound
        }
    }

    context("reading links") {
        test("reads the target of a symbolic link and of a junction") {
            val fixture = NtFixture()
            fixture.api.link(parent = fixture.data, name = "link", target = FILE)
            fixture.api.link(
                parent = fixture.data,
                name = JUNCTION,
                target = REAL_PATH,
                tag = NtConstants.TAG_MOUNT_POINT,
                isDirectory = true,
            )
            val root = fixture.root()

            root.readSymbolicLink("link").ok() shouldBe FILE
            root.readSymbolicLink(JUNCTION).ok() shouldBe REAL_PATH
        }

        test("reports an entry that is no link") {
            val fixture = NtFixture()
            fixture.api.file(fixture.data, FILE)

            fixture.handle.readSymbolicLink(FILE) shouldFailWith FileError.NotLink
        }

        test("refuses a record longer than its buffer") {
            val fixture = NtFixture()
            fixture.api.link(parent = fixture.data, name = "link", target = FILE)
            fixture.api.hostileReparse = ByteArray(NtConstants.REPARSE_SIZE * 2)

            fixture.handle.readSymbolicLink("link") shouldFailWith FileError.Failed
        }
    }
})
