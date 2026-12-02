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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.local.internal.windows

import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.LockMode
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.OpenMode
import com.davils.katalog.local.internal.host.fixture.INNER
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.host.fixture.windowsRoot
import com.davils.katalog.local.internal.windows.fixture.WindowsFixture
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import kotlin.time.Duration

private const val NOTES: String = "notes"
private const val HELLO: String = "hello"
private const val LINK: String = "link"
private const val OTHER: String = "other"
private const val PRIVATE: String = "private"
private const val ACCESS_DENIED: Long = 5
private const val SID: String = "S-1-5-21-1-2-3-1001"
private const val UNKNOWN_TAG: Int = 0xA000_0019.toInt()
private const val LONG_SID_DIGITS: Int = 300
private const val LONG_PATH: Int = 40_000
private const val SHARE: String = """\\server\x"""
private const val TOO_LONG_TARGET: Int = LocalLimits.MAX_LINK_TARGET_LENGTH - 3

private val notes: List<String> = listOf(NOTES)

private fun ownerOnly(sid: String): WindowsFixture {
    val windows = WindowsFixture(HostOptions(isOwnerOnly = true))
    windows.api.sid = sid
    return windows
}

private fun WindowsFixture.created(): Any? = host.createDirectory(listOf(PRIVATE)).failure()

class WindowsDiskTest : FunSpec({
    context("files on Windows") {
        test("are written atomically, read, listed and stat-ed") {
            val windows = WindowsFixture()
            windows.api.pageSize = 1

            windows.host.write(notes, HELLO.encodeToByteArray()).value()

            windows.read(NOTES).value() shouldBe HELLO
            windows.list().value() shouldBe listOf(INNER, NOTES)
            windows.stat(NOTES).permissions shouldBe HostPermission.ownerOnlyFile
            windows.stat(INNER).kind shouldBe NodeKind.Directory
            windows.stat().kind shouldBe NodeKind.Directory
            windows.api.flushes shouldBe 2
            windows.api.openHandles shouldBe 1
        }

        test("are moved, deleted and made read-only") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES, content = HELLO)
            windows.api.file(windows.inner, OTHER)

            windows.host.move(from = notes, to = listOf(INNER, OTHER), replaces = true).value()
            windows.host.setPermissions(listOf(INNER, OTHER), setOf(HostPermission.OwnerRead)).value()

            windows.stat(INNER, OTHER).permissions shouldBe setOf(HostPermission.OwnerRead)
            windows.host.delete(listOf(INNER, OTHER)).value()
            windows.host.delete(listOf(INNER)).value()
            windows.api.root.children.keys shouldBe emptySet()
        }

        test("are locked by handle and wait for another process") {
            val windows = WindowsFixture()
            val file = windows.api.file(windows.api.root, NOTES, content = HELLO)

            val locked = windows.host.lock(
                path = notes,
                mode = LockMode.Exclusive,
                timeout = Duration.ZERO,
                creates = false,
            )
            val held = locked.value()
            file.isLocked shouldBe true
            held.close()
            file.isLocked shouldBe false
            file.isHeldElsewhere = true

            val waited = windows.host.lock(
                path = notes,
                mode = LockMode.Shared,
                timeout = Duration.ZERO,
                creates = false,
            )
            waited.failure() shouldBe HostFailure.Timeout
        }
    }

    context("the owner of a file") {
        test("is named by its security identifier") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES, content = HELLO)

            windows.stat(NOTES).owner shouldBe SID
            windows.api.openHandles shouldBe 1
        }

        test("is left out when it cannot be read and the file is still stat-ed") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES, content = HELLO)

            windows.api.fail("ownerSid", ACCESS_DENIED)
            windows.stat(NOTES).owner shouldBe null
            windows.api.fail("openBeneath", ACCESS_DENIED)
            windows.stat(NOTES).owner shouldBe null
            windows.stat(NOTES).kind shouldBe NodeKind.File
            windows.api.openHandles shouldBe 1
        }
    }

    context("the owner only") {
        test("protects new directories and staged files with a descriptor of the user") {
            val windows = WindowsFixture(HostOptions(isOwnerOnly = true, isCreatingRoot = true))

            windows.host.createDirectory(listOf(PRIVATE)).value()
            windows.host.write(notes, HELLO.encodeToByteArray()).value()

            windows.created shouldBe listOf(windowsRoot to true)
            windows.api.descriptors shouldContain "D:P(A;OICI;FA;;;$SID)(A;OICI;FA;;;SY)"
            windows.api.descriptors shouldContain "D:P(A;;FA;;;$SID)(A;;FA;;;SY)"
        }

        test("is refused when the user is unknown") {
            val failed = ownerOnly(SID)
            failed.api.fail("currentUserSid", ACCESS_DENIED)

            failed.created() shouldBe HostFailure.AccessDenied
            ownerOnly("nobody").created() shouldBe HostFailure.AccessDenied
            ownerOnly("S-1-" + "1".repeat(LONG_SID_DIGITS)).created() shouldBe HostFailure.Io
            ownerOnly("").created() shouldBe HostFailure.Io
        }
    }

    context("links on Windows") {
        test("are created as reparse points, read and followed inside the root") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES, content = HELLO)
            windows.api.link(parent = windows.api.root, name = "unknown", target = "x", tag = UNKNOWN_TAG)

            windows.host.createLink(listOf(LINK), NOTES).value()
            windows.host.createLink(listOf("absolute"), """C:\srv\katalog\notes""").value()
            windows.host.createLink(listOf("share"), SHARE).value()

            windows.host.readLink(listOf(LINK)).value() shouldBe NOTES
            windows.host.readLink(listOf("share")).value() shouldBe SHARE
            windows.host.readLink(listOf("unknown")).failure() shouldBe HostFailure.WrongKind
            windows.read("absolute").value() shouldBe HELLO
            windows.stat(LINK).kind shouldBe NodeKind.SymbolicLink
        }

        test("are removed when the reparse point cannot be written and refused when too long") {
            val windows = WindowsFixture()
            val tooLong = """C:\""" + "a".repeat(TOO_LONG_TARGET)
            windows.api.fail("writeReparse", ACCESS_DENIED)

            windows.host.createLink(listOf(LINK), NOTES).failure() shouldBe HostFailure.AccessDenied
            windows.api.root.children.keys shouldBe setOf(INNER)
            windows.host.createLink(listOf(LINK), tooLong).failure() shouldBe HostFailure.InvalidArgument
        }

        test("are neither opened as a directory nor as a file") {
            val windows = WindowsFixture()
            windows.api.link(windows.api.root, LINK, target = INNER)
            val root = windows.root()

            windows.disk.openDirectory(root, LINK).failure() shouldBe HostFailure.Confinement
            val linked = windows.disk.openFile(parent = root, name = LINK, mode = OpenMode.Read, isOwnerOnly = false)
            linked.failure() shouldBe HostFailure.WrongKind
            windows.disk.readLink(root, INNER).failure() shouldBe HostFailure.WrongKind
            windows.disk.attributes(root, """a\b""").failure() shouldBe HostFailure.InvalidName
            root.close()
            windows.api.openHandles shouldBe 1
        }
    }

    context("confinement on Windows") {
        test("denies a directory whose final path lies outside the root") {
            val windows = WindowsFixture()
            windows.api.file(windows.inner, NOTES, content = HELLO)
            windows.api.finalPathOverride = """\\?\D:\elsewhere"""

            windows.list(INNER).failure() shouldBe HostFailure.Confinement
            windows.api.openHandles shouldBe 1
        }

        test("retries without refusing reparse points where the system lacks that flag") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES, content = HELLO)
            windows.api.isRefusingDontReparse = true

            windows.stat(NOTES).size shouldBe HELLO.length.toLong()
            windows.stat(NOTES).kind shouldBe NodeKind.File
        }

        test("reports a final path that fails, is empty or does not fit") {
            val failing = WindowsFixture()
            failing.api.fail("finalPath", ACCESS_DENIED)
            val long = WindowsFixture()
            long.api.finalPathOverride = "x".repeat(LONG_PATH)
            val empty = WindowsFixture()
            empty.api.finalPathOverride = ""

            failing.list(INNER).failure() shouldBe HostFailure.AccessDenied
            long.list(INNER).failure() shouldBe HostFailure.Io
            empty.list(INNER).failure() shouldBe HostFailure.Io
        }

        test("reports a root that is missing") {
            val windows = WindowsFixture()
            val other = HostPath.parse("""C:\other""", windowsRoot.style)

            windows.disk.openRoot(other).failure() shouldBe HostFailure.NotFound
        }
    }

    context("calls that fail") {
        test("report the failure of stat, identify, listing and flushing") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES, content = HELLO)

            windows.api.fail("stat", ACCESS_DENIED)
            windows.host.stat(notes, followsLinks = false).failure() shouldBe HostFailure.AccessDenied
            windows.api.fail("identify", ACCESS_DENIED)
            windows.host.stat(notes, followsLinks = false).failure() shouldBe HostFailure.AccessDenied
            windows.api.fail("readDirectory", ACCESS_DENIED)
            windows.list().failure() shouldBe HostFailure.AccessDenied
            windows.api.fail("readReparse", ACCESS_DENIED)
            windows.disk.readLink(windows.root(), INNER).failure() shouldBe HostFailure.AccessDenied
            windows.api.fail("flush", ACCESS_DENIED)
            windows.host.delete(notes).failure() shouldBe HostFailure.AccessDenied
        }

        test("report a listing beyond its limit") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES)
            val path = WideText.of(windows.api.rootText)
            val handle = windows.calls.handleOf(windows.api.openRoot(path.buffer, path.length)).value()

            windows.calls.names(handle, limit = 1).failure() shouldBe HostFailure.TooLarge
            windows.calls.names(handle, limit = 2).value() shouldBe listOf(INNER, NOTES)
            handle.close()
        }
    }

    context("an open file on Windows") {
        test("reads to its end, writes in place and reports failures") {
            val windows = WindowsFixture()
            windows.api.file(windows.api.root, NOTES, content = HELLO)
            val root = windows.root()
            val opened = windows.disk.openFile(
                parent = root,
                name = NOTES,
                mode = OpenMode.ReadWrite,
                isOwnerOnly = false,
            )
            val file = opened.value()

            file.read(position = 0, target = ByteBuffer.allocate(HELLO.length)).value() shouldBe HELLO.length
            file.read(position = HELLO.length.toLong(), target = ByteBuffer.allocate(1)).value() shouldBe -1
            file.read(position = 0, target = ByteBuffer.allocate(0)).value() shouldBe 0
            file.write(position = 0, source = ByteBuffer.wrap(byteArrayOf(1))).value() shouldBe 1
            file.size().value() shouldBe HELLO.length.toLong()
            (file.identity() != null) shouldBe true
            windows.api.fail("identify", ACCESS_DENIED)
            file.identity() shouldBe null
            windows.api.fail("read", ACCESS_DENIED)
            file.read(position = 0, target = ByteBuffer.allocate(1)).failure() shouldBe HostFailure.AccessDenied
            windows.api.fail("write", ACCESS_DENIED)
            val written = file.write(position = 0, source = ByteBuffer.wrap(byteArrayOf(1)))
            written.failure() shouldBe HostFailure.AccessDenied
            windows.api.fail("lock", ACCESS_DENIED)
            file.tryLock(isShared = true).failure() shouldBe HostFailure.AccessDenied
            file.close()
            root.close()
            windows.api.openHandles shouldBe 1
        }
    }
})
