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

package com.davils.katalog.local.internal.host

import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.host.fixture.DiskCall
import com.davils.katalog.local.internal.host.fixture.INNER
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.hostOf
import com.davils.katalog.local.internal.host.fixture.lockTable
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.host.fixture.windowsRoot
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import kotlin.time.Duration.Companion.hours

private const val TEXT: String = "hello world"
private const val WORLD: String = "world"
private const val WORLD_OFFSET: Long = 6
private const val NOTES: String = "notes"
private const val DEVICE: String = "device"
private const val HOUR_MILLIS: Long = 3_600_000
private const val TWO_HOURS_MILLIS: Long = 2 * HOUR_MILLIS
private const val FAR_OFFSET: Long = 100
private const val LONG_LENGTH: Int = 50

private val notes: List<String> = listOf(NOTES)

private fun open(disk: MemoryDisk, root: HostPath, options: HostOptions = HostOptions()): HostResult<LocalHost> =
    LocalHost.open(disk = disk, rootPath = root, options = options, locks = lockTable())

private fun LocalHost.text(offset: Long, length: Int): String {
    val bytes = read(notes, offset = offset, length = length).value()
    return bytes.decodeToString()
}

class LocalHostTest : FunSpec({
    context("opening a root") {
        test("refuses a root in another style and reports a root that is missing") {
            val disk = MemoryDisk()

            open(disk, windowsRoot).failure() shouldBe HostFailure.InvalidArgument
            open(disk, posixRoot).failure() shouldBe HostFailure.NotFound
        }

        test("creates the root for the owner when asked to") {
            val disk = MemoryDisk()

            val host = open(disk, posixRoot, HostOptions(isCreatingRoot = true, isOwnerOnly = true)).value()

            host.stat(emptyList()).value().permissions shouldBe HostPermission.ownerOnlyDirectory
            host.rootPath shouldBe posixRoot
        }

        test("reports a root that cannot be created") {
            val disk = MemoryDisk()
            disk.fail(DiskCall.CreateRoot, HostFailure.AccessDenied)

            open(disk, posixRoot, HostOptions(isCreatingRoot = true)).failure() shouldBe HostFailure.AccessDenied
        }

        test("sweeps staging files that outlived the grace period") {
            val disk = MemoryDisk()
            val root = disk.root(posixRoot)
            disk.file(root, ReservedNames.staging("old"))
            disk.now = TWO_HOURS_MILLIS
            disk.file(root, ReservedNames.staging("young"))
            disk.directory(root, ReservedNames.staging("directory"))

            hostOf(disk, HostOptions(nowMillis = { TWO_HOURS_MILLIS }, stagingGrace = 1.hours))

            root.children.keys shouldBe setOf(ReservedNames.staging("young"), ReservedNames.staging("directory"))
        }
    }

    context("stat") {
        test("reads the root, a file and refuses invalid names") {
            val disk = MemoryDisk()
            disk.file(disk.root(posixRoot), NOTES, content = TEXT)
            val host = hostOf(disk)

            host.stat(emptyList()).value().kind shouldBe NodeKind.Directory
            host.stat(notes).value().size shouldBe TEXT.length.toLong()
            host.stat(listOf("..")).failure() shouldBe HostFailure.InvalidName
            host.stat(listOf("missing")).failure() shouldBe HostFailure.NotFound
        }
    }

    context("listing") {
        test("sorts the entries, hides staging files and counts refused names") {
            val disk = MemoryDisk()
            val root = disk.root(posixRoot)
            disk.file(root, "b")
            disk.directory(root, "a")
            disk.file(root, "bad\u0001")
            disk.file(root, ReservedNames.staging("pending"))
            val host = hostOf(disk)

            val listing = host.list(emptyList()).value()

            listing.entries.map { entry -> entry.name } shouldBe listOf("a", "b")
            listing.refused shouldBe 1
        }

        test("refuses names that differ only in letter case on Windows") {
            val disk = MemoryDisk(style = PathStyle.Windows)
            val root = disk.root(windowsRoot)
            disk.file(root, "Readme")
            disk.file(root, "README")
            disk.file(root, "other")
            val host = hostOf(disk, root = windowsRoot)

            val listing = host.list(emptyList()).value()

            listing.entries.map { entry -> entry.name } shouldBe listOf("other")
            listing.refused shouldBe 2
        }

        test("drops entries that vanish and refuses a file or a directory too large") {
            val disk = MemoryDisk()
            val root = disk.root(posixRoot)
            val inner = disk.directory(root, INNER)
            disk.file(inner, "gone")
            disk.file(root, NOTES)
            val host = hostOf(disk)

            disk.fail(DiskCall.Attributes, HostFailure.NotFound, name = "gone")
            host.list(listOf(INNER)).value().entries shouldBe emptyList()
            host.list(notes).failure() shouldBe HostFailure.NotDirectory
            disk.fail(DiskCall.Names, HostFailure.TooLarge)
            host.list(emptyList()).failure() shouldBe HostFailure.TooLarge
            disk.fail(DiskCall.OpenDirectory, HostFailure.Io)
            host.list(listOf(INNER)).failure() shouldBe HostFailure.Io
        }

        test("sweeps a subdirectory on request") {
            val disk = MemoryDisk()
            val inner = disk.directory(disk.root(posixRoot), INNER)
            val staging = ReservedNames.staging("x")
            disk.file(inner, staging)
            val host = hostOf(disk, HostOptions(nowMillis = { TWO_HOURS_MILLIS }))

            disk.fail(DiskCall.Attributes, HostFailure.NotFound, name = staging)
            host.sweep(listOf(INNER)).value() shouldBe 0
            host.sweep(listOf(INNER)).value() shouldBe 1
            host.sweep(listOf(INNER)).value() shouldBe 0
        }
    }

    context("open resources") {
        test("are refused once they were closed") {
            val resources = OpenResources(limit = 1)
            val first = HostLock(LockMode.Shared) { null }

            resources.add(first) shouldBe true
            resources.add(HostLock(LockMode.Shared) { null }) shouldBe false
            resources.closeAll()

            first.isHeld shouldBe false
            resources.add(first) shouldBe false
            resources.size shouldBe 0
        }
    }

    context("reading") {
        test("returns a range and stops at the end of the file") {
            val disk = MemoryDisk()
            disk.file(disk.root(posixRoot), NOTES, content = TEXT)
            val host = hostOf(disk)

            host.text(offset = WORLD_OFFSET, length = WORLD.length) shouldBe WORLD
            host.text(offset = WORLD_OFFSET, length = LONG_LENGTH) shouldBe WORLD
            host.text(offset = 0, length = 0) shouldBe ""
            host.text(offset = FAR_OFFSET, length = WORLD.length) shouldBe ""
        }

        test("refuses a negative range, a range beyond the limit and what is no file") {
            val disk = MemoryDisk()
            val root = disk.root(posixRoot)
            disk.directory(root, INNER)
            disk.device(root, DEVICE)
            val host = hostOf(disk)
            val tooLong = LocalLimits.MAX_READ_LENGTH + 1

            host.read(notes, offset = -1, length = 1).failure() shouldBe HostFailure.InvalidArgument
            host.read(notes, offset = 0, length = -1).failure() shouldBe HostFailure.InvalidArgument
            host.read(notes, offset = 0, length = tooLong).failure() shouldBe HostFailure.TooLarge
            host.read(listOf(INNER), offset = 0, length = 1).failure() shouldBe HostFailure.IsDirectory
            host.read(listOf(DEVICE), offset = 0, length = 1).failure() shouldBe HostFailure.WrongKind
            host.read(emptyList(), offset = 0, length = 1).failure() shouldBe HostFailure.Confinement
            host.read(listOf(DEVICE, "x"), offset = 0, length = 1).failure() shouldBe HostFailure.NotDirectory
        }

        test("reports a failed read") {
            val disk = MemoryDisk()
            disk.file(disk.root(posixRoot), NOTES, content = TEXT)
            val host = hostOf(disk)
            disk.fail(DiskCall.Read, HostFailure.Io)

            host.read(notes, offset = 0, length = 1).failure() shouldBe HostFailure.Io
            disk.openHandles shouldBe 1
        }

        test("opens a reader that the host closes with itself") {
            val disk = MemoryDisk()
            disk.file(disk.root(posixRoot), NOTES, content = TEXT)
            val host = hostOf(disk)
            val reader = host.openReader(notes).value()
            val buffer = ByteBuffer.allocate(TEXT.length)

            reader.read(position = 0, target = buffer).value() shouldBe TEXT.length
            reader.size().value() shouldBe TEXT.length.toLong()
            host.openResources shouldBe 1
            host.close()
            host.close()
            reader.close()

            reader.read(position = 0, target = buffer).failure() shouldBe HostFailure.Closed
            reader.size().failure() shouldBe HostFailure.Closed
            host.openResources shouldBe 0
            disk.openHandles shouldBe 0
            host.stat(emptyList()).failure() shouldBe HostFailure.Closed
            host.move(from = listOf("a"), to = listOf("b"), replaces = false).failure() shouldBe HostFailure.Closed
        }

        test("refuses more open streams than the limit") {
            val disk = MemoryDisk()
            disk.file(disk.root(posixRoot), NOTES, content = TEXT)
            val host = hostOf(disk)

            repeat(LocalLimits.MAX_OPEN_STREAMS) { host.openReader(notes).value() }

            host.openReader(notes).failure() shouldBe HostFailure.Limit
            disk.openHandles shouldBe LocalLimits.MAX_OPEN_STREAMS + 1
        }
    }
})
