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

package com.davils.katalog.local

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FilePermission
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.files.ensureExists
import com.davils.katalog.files.info
import com.davils.katalog.files.infoOrNull
import com.davils.katalog.files.permissions
import com.davils.katalog.files.setPermissions
import com.davils.katalog.files.setReadOnly
import com.davils.katalog.files.write
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.scratch
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import com.davils.katalog.local.internal.disk.ProviderFailures
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.time.Duration

private val A: RelativePath = RelativePath.parse(NOTES)
private val ONE: RelativePath = RelativePath.parse("one")
private const val OWNER_READ_EXECUTE: Int = 0x140
private const val OWNER_ALL: Int = 0x1C0

private const val LOCKED: String = "locked"
private val STALE: String = ReservedNames.staging("0123456789abcdef0123456789abcdef")

class LocalProviderTest : FunSpec({
    context("the session") {
        test("opens the root on the first call and answers unavailable once it is closed") {
            written { written ->
                val provider = written.provider

                provider.attributes(A).valueOf().size shouldBe HELLO.length.toLong()
                provider.createDirectory(ONE).valueOf().kind shouldBe FileKind.Directory
                provider.close()
                provider.close()

                provider.isClosed shouldBe true
                provider.attributes(A).failureOf() shouldBe ProviderFailures.closed
                provider.toString() shouldBe "LocalProvider(isClosed=true, ${provider.configuration})"
            }
        }

        test("reports a missing root and opens it once it exists") {
            scratch { base ->
                val root = base.directory("later")
                val provider = Platforms.provider(root)

                provider.attributes(A).failureOf() shouldBe FileFailure.NotFound
                root.file(NOTES).write(HELLO) { createParents() }
                provider.attributes(A).valueOf().kind shouldBe FileKind.File
                provider.close()
            }
        }

        test("creates a missing root, for its owner only where asked") {
            scratch { base ->
                val shared = base.directory("shared")
                val owned = base.directory("owned")
                val sharing = Platforms.provider(shared) { isRootCreated = true }
                val owning = Platforms.provider(owned) {
                    isRootCreated = true
                    isOwnerOnly = true
                }

                sharing.list(RelativePath.EMPTY).valueOf() shouldBe emptyList()
                owning.list(RelativePath.EMPTY).valueOf() shouldBe emptyList()

                val permissions = owning.permissions(RelativePath.EMPTY).valueOf()
                if (isPosix) (FilePermission.GroupRead in permissions) shouldBe false
                if (isPosix) (FilePermission.OwnerWrite in permissions) shouldBe true
                shared.info().isDirectory shouldBe true
                sharing.close()
                owning.close()
            }
        }

        test("refuses every operation on a disk that does not confine access below the root") {
            scratch { base ->
                val root = base.directory("unconfined")
                val unconfined = Platforms.of(isAccessConfined = { false })
                val provider = Platforms.provider(root = root, platform = unconfined) { isRootCreated = true }

                provider.attributes(A).failureOf() shouldBe FileFailure.Unsupported(FileOperation.Read)
                provider.list(RelativePath.EMPTY).failureOf() shouldBe FileFailure.Unsupported(FileOperation.List)
                provider.createDirectory(ONE).failureOf() shouldBe FileFailure.Unsupported(FileOperation.Create)
                provider.watch().failureOf() shouldBe FileFailure.Unsupported(FileOperation.Watch)
                root.infoOrNull() shouldBe null
                provider.close()
            }
        }

        test("sweeps the staging files a crash left behind once their grace has passed") {
            scratch { root ->
                root.file(STALE).write(HELLO)
                root.file(NOTES).write(HELLO)
                val keeping = Platforms.provider(root)
                val sweeping = Platforms.provider(root) { stagingGrace = Duration.ZERO }

                val kept = keeping.list(RelativePath.EMPTY).valueOf()
                kept.map { entry -> entry.name } shouldBe listOf(NOTES)
                root.file(STALE).infoOrNull() shouldNotBe null
                sweeping.attributes(A).valueOf()
                root.file(STALE).infoOrNull() shouldBe null
                keeping.close()
                sweeping.close()
            }
        }
    }

    context("listing") {
        test("hides staging files and names the host refuses, and sweeps only stale staging files") {
            scratch { root ->
                root.file(NOTES).write(HELLO)
                if (isPosix) root.file("bad\u0001name").write(HELLO)
                root.directory(STALE).ensureExists()
                val provider = Platforms.provider(root) { stagingGrace = Duration.ZERO }

                val listed = provider.list(RelativePath.EMPTY).valueOf()
                listed.map { entry -> entry.name } shouldBe listOf(NOTES)
                root.directory(STALE).infoOrNull() shouldNotBe null
                provider.close()
            }
        }

        test("sweeps a stale staging file of the directory it lists") {
            scratch { root ->
                val directory = root.directory("dir")
                directory.ensureExists()
                directory.file(STALE).write(HELLO)
                val provider = Platforms.provider(root) { stagingGrace = Duration.ZERO }

                val listed = provider.list(RelativePath.parse("dir")).valueOf()

                listed shouldBe emptyList()
                directory.file(STALE).infoOrNull() shouldBe null
                provider.close()
            }
        }

        test("keeps a stale staging file it cannot remove").config(enabledIf = { isPosix }) {
            scratch { root ->
                val locked = root.directory(LOCKED)
                locked.ensureExists()
                locked.file(STALE).write(HELLO)
                locked.setPermissions(permissions(OWNER_READ_EXECUTE))
                val provider = Platforms.provider(root) { stagingGrace = Duration.ZERO }

                val listed = provider.list(RelativePath.parse(LOCKED)).valueOf()

                locked.setPermissions(permissions(OWNER_ALL))
                listed shouldBe emptyList()
                locked.file(STALE).infoOrNull() shouldNotBe null
                provider.close()
            }
        }

        test("keeps a stale staging file Windows refuses to delete while it is read-only").config(
            enabledIf = { !isPosix },
        ) {
            scratch { root ->
                val directory = root.directory(LOCKED)
                directory.ensureExists()
                val staged = directory.file(STALE)
                staged.write(HELLO)
                staged.setReadOnly(true)
                val provider = Platforms.provider(root) { stagingGrace = Duration.ZERO }

                val listed = provider.list(RelativePath.parse(LOCKED)).valueOf()
                val kept = staged.infoOrNull()

                staged.setReadOnly(false)
                provider.close()
                listed shouldBe emptyList()
                kept shouldNotBe null
            }
        }

        test("refuses a file") {
            written { written ->
                written.provider.list(A).failureOf() shouldBe
                    FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
            }
        }
    }

    context("moving") {
        test("refuses a target inside the source or the root itself") {
            written { written ->
                written.provider.createDirectory(ONE).valueOf()

                val inside = written.provider.move(source = ONE, target = ONE.resolve("two"), isOverwriting = false)
                val onto = written.provider.move(source = A, target = RelativePath.EMPTY, isOverwriting = false)

                inside.failureOf() shouldBe FileFailure.TargetInsideSource
                onto.failureOf() shouldBe FileFailure.TargetInsideSource
            }
        }
    }

    context("the owner") {
        test("is the owner the disk names and a missing file is not found") {
            written { written ->
                val owner = written.provider.owner(A)

                if (isPosix) owner.valueOf().user.isNotEmpty() shouldBe true
                written.provider.owner(RelativePath.parse("missing")).failureOf() shouldBe FileFailure.NotFound
            }
        }
    }
})
