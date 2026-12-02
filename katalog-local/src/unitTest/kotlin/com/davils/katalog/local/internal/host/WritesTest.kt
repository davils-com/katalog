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

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.Durability
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.SymbolicLinkPolicy
import com.davils.katalog.local.internal.host.fixture.DiskCall
import com.davils.katalog.local.internal.host.fixture.INNER
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.MemoryNode
import com.davils.katalog.local.internal.host.fixture.WriteFixture
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.fixedStaging
import com.davils.katalog.local.internal.host.fixture.fixedUuids
import com.davils.katalog.local.internal.host.fixture.hostOf
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.host.fixture.windowsRoot
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.nio.ByteBuffer

private const val NOTES: String = "notes"
private const val OLD: String = "old"
private const val INNER_OLD: String = "$INNER/$OLD"
private const val LINK: String = "link"
private const val OTHER: String = "other"
private const val MADE: String = "made"
private const val MISSING: String = "missing"
private const val LIMIT: Long = 3
private const val SYNCS_OF_TWO_MOVES: Int = 4
private const val FAKE_ID: Long = 99

private val ownerReadWrite: Set<HostPermission> = setOf(HostPermission.OwnerRead, HostPermission.OwnerWrite)

class WritesTest : FunSpec({
    context("writing a whole file") {
        test("stages, flushes, renames and flushes the directory") {
            val tree = WriteFixture()
            tree.disk.file(tree.root, NOTES, content = OLD).permissions = ownerReadWrite

            tree.write(NOTES).value()

            tree.content(NOTES) shouldBe WriteFixture.NEW_CONTENT
            tree.permissionsOf(tree.root, NOTES) shouldBe ownerReadWrite
            tree.disk.count(DiskCall.Force) shouldBe 1
            tree.disk.count(DiskCall.Sync) shouldBe 1
            tree.disk.openHandles shouldBe 1
            tree.root.children.keys shouldBe setOf(INNER, NOTES)
        }

        test("gives a new file the permissions of the mount and skips the flush of the directory when fast") {
            val shared = WriteFixture(durability = Durability.Fast)
            val owned = WriteFixture(isOwnerOnly = true)

            shared.write(NOTES).value()
            owned.write("$INNER/$NOTES").value()

            shared.permissionsOf(shared.root, NOTES) shouldBe HostPermission.sharedFile
            owned.permissionsOf(owned.inner, NOTES) shouldBe HostPermission.ownerOnlyFile
            shared.disk.count(DiskCall.Sync) shouldBe 0
        }

        test("creates the staging file for the owner only") {
            val tree = WriteFixture()
            val staged = tree.host.stage(listOf(NOTES), maxBytes = LIMIT).value()

            tree.permissionsOf(tree.root, tree.staging) shouldBe HostPermission.ownerOnlyFile
            staged.close()
            tree.root.children.keys shouldBe setOf(INNER)
        }

        test("refuses to replace a link, a directory or a device") {
            val tree = WriteFixture()
            tree.disk.link(tree.root, LINK, target = NOTES)
            tree.disk.device(tree.root, "device")

            tree.write(LINK).failure() shouldBe HostFailure.WrongKind
            tree.write(INNER).failure() shouldBe HostFailure.IsDirectory
            tree.write("device").failure() shouldBe HostFailure.WrongKind
            tree.write("").failure() shouldBe HostFailure.InvalidName
            tree.host.write(emptyList(), ByteArray(0)).failure() shouldBe HostFailure.Confinement
            tree.disk.openHandles shouldBe 1
        }

        test("refuses a link that replaced the target while the content was staged") {
            val tree = WriteFixture()
            val staged = tree.host.stage(listOf(NOTES), maxBytes = LIMIT).value()
            tree.disk.link(tree.root, NOTES, target = "elsewhere")

            staged.write(OLD.encodeToByteArray()).value()

            staged.commit().failure() shouldBe HostFailure.WrongKind
            tree.root.children.keys shouldBe setOf(INNER, NOTES)
            tree.disk.openHandles shouldBe 1
        }

        test("refuses more bytes than allowed and writes after the end") {
            val tree = WriteFixture()
            val staged = tree.host.stage(listOf(NOTES), maxBytes = LIMIT).value()

            staged.write(OLD.encodeToByteArray()).value()

            staged.size shouldBe LIMIT
            staged.write(ByteBuffer.allocate(1)).failure() shouldBe HostFailure.TooLarge
            staged.commit().value()
            staged.commit().failure() shouldBe HostFailure.Closed
            staged.write(ByteBuffer.allocate(1)).failure() shouldBe HostFailure.Closed
            staged.close()
            tree.host.openResources shouldBe 0
        }

        test("removes the staging file when a step fails") {
            val steps = listOf(DiskCall.Write, DiskCall.Force, DiskCall.SetPermissions, DiskCall.Rename, DiskCall.Sync)

            steps.forEach { step ->
                val tree = WriteFixture()
                tree.disk.fail(step, HostFailure.Io)

                tree.write(NOTES).failure() shouldBe HostFailure.Io

                tree.root.children.containsKey(tree.staging) shouldBe false
                tree.disk.openHandles shouldBe 1
            }
        }

        test("reports a staging file that cannot be created or an unreadable target") {
            val tree = WriteFixture()

            tree.disk.fail(DiskCall.OpenFile, HostFailure.AccessDenied)
            tree.write(NOTES).failure() shouldBe HostFailure.AccessDenied
            tree.disk.fail(DiskCall.Attributes, HostFailure.Io, name = NOTES)
            tree.write(NOTES).failure() shouldBe HostFailure.Io
            tree.disk.openHandles shouldBe 1
        }

        test("stages on Windows with the permissions of the directory") {
            val disk = MemoryDisk(style = PathStyle.Windows)
            val root = disk.root(windowsRoot)
            val host = hostOf(disk, HostOptions(uuids = fixedUuids), root = windowsRoot)
            val staging = fixedStaging()

            val staged = host.stage(listOf(NOTES), maxBytes = 1).value()

            root.children.getValue(staging).permissions shouldBe HostPermission.sharedFile
            staged.close()
            root.children.keys shouldBe emptySet()
        }
    }

    context("moving") {
        test("renames, replaces when asked to and flushes both directories") {
            val tree = WriteFixture()
            tree.disk.file(tree.root, OLD, content = OLD)
            tree.disk.file(tree.root, WriteFixture.NEW_CONTENT)

            tree.move(OLD to INNER_OLD, replaces = false).value()
            tree.move(INNER_OLD to WriteFixture.NEW_CONTENT, replaces = false).failure() shouldBe
                HostFailure.AlreadyExists
            tree.move(INNER_OLD to WriteFixture.NEW_CONTENT).value()

            tree.content(WriteFixture.NEW_CONTENT) shouldBe OLD
            tree.disk.count(DiskCall.Sync) shouldBe SYNCS_OF_TWO_MOVES
        }

        test("refuses a link, a mismatch of kinds and names that are invalid or missing") {
            val tree = WriteFixture()
            tree.disk.file(tree.root, NOTES)
            tree.disk.link(tree.root, LINK, target = NOTES)
            tree.disk.directory(tree.root, OTHER)

            tree.move(NOTES to LINK).failure() shouldBe HostFailure.WrongKind
            tree.move(NOTES to INNER).failure() shouldBe HostFailure.IsDirectory
            tree.move(INNER to NOTES).failure() shouldBe HostFailure.NotDirectory
            tree.move(INNER to OTHER).value()
            tree.move(MISSING to "x").failure() shouldBe HostFailure.NotFound
            tree.move(".." to "x").failure() shouldBe HostFailure.InvalidName
            tree.move("x" to "..").failure() shouldBe HostFailure.InvalidName
            tree.move("" to "x").failure() shouldBe HostFailure.Confinement
            tree.move(NOTES to "$MISSING/x").failure() shouldBe HostFailure.NotFound
            tree.disk.fail(DiskCall.Attributes, HostFailure.Io, name = "x")
            tree.move(NOTES to "x").failure() shouldBe HostFailure.Io
        }
    }

    context("deleting") {
        test("removes a file, a link and an empty directory") {
            val tree = WriteFixture()
            tree.disk.file(tree.root, NOTES)
            tree.disk.link(tree.root, LINK, target = INNER)

            tree.host.delete(listOf(LINK)).value()
            tree.host.delete(listOf(NOTES)).value()
            tree.host.delete(listOf(INNER)).value()

            tree.root.children.keys shouldBe emptySet()
            tree.host.delete(listOf(NOTES)).failure() shouldBe HostFailure.NotFound
        }
    }

    context("creating a directory") {
        test("creates it below its parent and refuses one that exists") {
            val tree = WriteFixture(isOwnerOnly = true)

            tree.host.createDirectory(listOf(INNER, MADE)).value()

            tree.permissionsOf(tree.inner, MADE) shouldBe HostPermission.ownerOnlyDirectory
            tree.host.createDirectory(listOf(INNER)).failure() shouldBe HostFailure.AlreadyExists
            tree.disk.fail(DiskCall.CreateDirectory, HostFailure.AccessDenied)
            tree.host.createDirectory(listOf("denied")).failure() shouldBe HostFailure.AccessDenied
            tree.disk.fail(DiskCall.Attributes, HostFailure.Io, name = "x")
            tree.host.createDirectory(listOf("x")).failure() shouldBe HostFailure.Io
        }

        test("stages it below the root when the disk cannot create below a handle") {
            val tree = WriteFixture(isBeneath = false)

            tree.host.createDirectory(listOf(INNER, MADE)).value()

            tree.inner.children
                .getValue(MADE)
                .shouldBeInstanceOf<MemoryNode.Directory>()
            tree.root.children.keys shouldBe setOf(INNER)
            tree.disk.count(DiskCall.Sync) shouldBe 2
        }

        test("denies a staged directory that is not where it was created and cleans up") {
            val tree = WriteFixture(isBeneath = false)
            tree.disk.before(DiskCall.Attributes) { name ->
                if (name == tree.staging) {
                    tree.root.children[name] = MemoryNode.File(
                        id = FAKE_ID,
                        content = ByteArray(0),
                    )
                }
            }

            tree.host.createDirectory(listOf(INNER, MADE)).failure() shouldBe HostFailure.Confinement

            tree.root.children.keys shouldBe setOf(INNER)
        }

        test("denies a staged directory that vanished before it was moved") {
            val tree = WriteFixture(isBeneath = false)
            tree.disk.before(DiskCall.Attributes) { name -> if (name == tree.staging) tree.root.children.remove(name) }

            tree.host.createDirectory(listOf(INNER, MADE)).failure() shouldBe HostFailure.Confinement
        }
    }

    context("links") {
        test("creates and reads a link in place or staged below the root") {
            val beneath = WriteFixture()
            val staged = WriteFixture(isBeneath = false)

            beneath.host.createLink(listOf(LINK), NOTES).value()
            staged.host.createLink(listOf(INNER, LINK), "../notes").value()

            beneath.host.readLink(listOf(LINK)).value() shouldBe NOTES
            staged.host.readLink(listOf(INNER, LINK)).value() shouldBe "../notes"
            beneath.host.readLink(listOf(INNER)).failure() shouldBe HostFailure.WrongKind
        }

        test("refuses a target that is empty, too long or holds a NUL") {
            val tree = WriteFixture()
            val tooLong = "a".repeat(n = LocalLimits.MAX_LINK_TARGET_LENGTH + 1)

            tree.host.createLink(listOf(LINK), "").failure() shouldBe HostFailure.InvalidArgument
            tree.host.createLink(listOf(LINK), "a\u0000").failure() shouldBe HostFailure.InvalidArgument
            tree.host.createLink(listOf(LINK), tooLong).failure() shouldBe HostFailure.InvalidArgument
            tree.host.createLink(listOf(INNER), NOTES).failure() shouldBe HostFailure.AlreadyExists
        }
    }

    context("permissions") {
        test("are set through a followed link and refused on a link itself") {
            val tree = WriteFixture()
            tree.disk.file(tree.root, NOTES)
            tree.disk.link(tree.root, LINK, target = NOTES)
            tree.disk.link(tree.root, "dangling", target = MISSING)
            val strict = hostOf(tree.disk, HostOptions(links = SymbolicLinkPolicy.DoNotFollow))

            tree.host.setPermissions(listOf(LINK), HostPermission.ownerOnlyFile).value()

            tree.permissionsOf(tree.root, NOTES) shouldBe HostPermission.ownerOnlyFile
            tree.host.setPermissions(listOf("dangling"), HostPermission.ownerOnlyFile).failure() shouldBe
                HostFailure.NotFound
            strict.setPermissions(listOf(LINK), HostPermission.ownerOnlyFile).failure() shouldBe HostFailure.WrongKind
        }
    }
})
