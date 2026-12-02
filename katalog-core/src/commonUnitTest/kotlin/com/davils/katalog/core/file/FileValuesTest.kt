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

package com.davils.katalog.core.file

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.Path
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val AT: Instant = Instant.fromEpochMilliseconds(0L)
private const val HIDDEN: String = "a‮b"
private const val OCTAL_FILE: Int = 0x1A4
private const val TOO_MANY_BITS: Int = 0x800
private const val TOO_MANY_POSIX_BITS: Int = 0x200

private fun link(target: String): FileAttributes =
    FileAttributes(kind = FileKind.SymbolicLink, size = 0L, modifiedAt = AT, linkTarget = target)

private const val STAMP: Long = 3L
private const val READABLE: Int = 0x124

private const val RW_R_R: String = "rw-r--r--"

class FileValuesTest : FunSpec({
    context("attributes") {
        test("tell their kind") {
            val file = FileAttributes(FileKind.File, size = 1L, modifiedAt = AT)
            file.isFile shouldBe true
            file.isDirectory shouldBe false
            file.isSymbolicLink shouldBe false
            link(HIDDEN).isSymbolicLink shouldBe true
            file shouldBe FileAttributes(FileKind.File, size = 1L, modifiedAt = AT)
            file.hashCode() shouldBe FileAttributes(FileKind.File, size = 1L, modifiedAt = AT).hashCode()
        }

        test("refuse a negative size and a target of a link longer than the limit") {
            shouldThrow<IllegalArgumentException> { FileAttributes(FileKind.File, size = -1L, modifiedAt = AT) }
            val longest = "a".repeat(FileSystemLimits.MAX_LINK_TARGET_LENGTH)
            link(longest).linkTarget shouldBe longest
            shouldThrow<IllegalArgumentException> {
                FileAttributes(kind = FileKind.SymbolicLink, size = 0L, modifiedAt = AT, linkTarget = longest + "a")
            }
        }

        test("show the target of a link escaped") {
            link(HIDDEN).toString() shouldNotContain "‮"
            FileAttributes(kind = FileKind.File, size = 0L, modifiedAt = AT).toString() shouldBe
                "FileAttributes(kind=File, size=0, modifiedAt=$AT)"
        }
    }

    context("permissions") {
        test("read and write the POSIX bits") {
            val permissions = FilePermissions.posix(OCTAL_FILE)
            permissions.octal shouldBe "0644"
            permissions.symbolic shouldBe RW_R_R
            permissions.toString() shouldBe RW_R_R
            permissions.posix shouldBe setOf(
                FilePermission.OwnerRead,
                FilePermission.OwnerWrite,
                FilePermission.GroupRead,
                FilePermission.OthersRead,
            )
            FilePermissions.parse(RW_R_R) shouldBe permissions
            FilePermissions.parse("rw-") shouldBe null
            FilePermissions.parse("xw-r--r--") shouldBe null
        }

        test("set and clear permissions and flags") {
            val permissions = FilePermissions.of(listOf(FilePermission.OwnerRead, FilePermission.Hidden))
            permissions.isHidden shouldBe true
            permissions.isReadOnly shouldBe true
            FilePermissions.DEFAULT_FILE.isReadOnly shouldBe false
            FilePermissions.DEFAULT_FILE.with(listOf(FilePermission.ReadOnly)).isReadOnly shouldBe true
            FilePermissions.DEFAULT_FILE.without(
                listOf(FilePermission.OwnerWrite),
            ) shouldBe FilePermissions.posix(READABLE)
            (FilePermission.OwnerRead in FilePermissions.NONE) shouldBe false
            FilePermissions.OWNER_ONLY_DIRECTORY.octal shouldBe "0700"
            FilePermissions.DEFAULT_DIRECTORY.octal shouldBe "0755"
        }

        test("refuse bits beyond their range") {
            shouldThrow<IllegalArgumentException> { FilePermissions(TOO_MANY_BITS) }
            shouldThrow<IllegalArgumentException> { FilePermissions.posix(TOO_MANY_POSIX_BITS) }
        }

        test("name an owner with both names escaped") {
            FileOwner(HIDDEN).toString() shouldNotContain "‮"
            FileOwner(user = "ada", group = HIDDEN).toString() shouldNotContain "‮"
            FileOwner("ada") shouldBe FileOwner("ada", null)
            FileOwner("ada").hashCode() shouldBe FileOwner("ada").hashCode()
            FileOwner("ada").group shouldBe null
        }
    }

    context("failures") {
        test("are values that show no secret") {
            val cause = IllegalStateException("secret")
            val failures = listOf(
                FileFailure.NotFound, FileFailure.AlreadyExists, FileFailure.NotEmpty, FileFailure.TargetInsideSource,
                FileFailure.NotMounted, FileFailure.Locked, FileFailure.Overloaded, FileFailure.ConfinementBreach,
                FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory),
                FileFailure.AccessDenied(FileOperation.Read, AccessRefusal.ReadOnlyMount),
                FileFailure.LimitExceeded(FileLimit.FileSize, actual = 2L, allowed = 1L),
                FileFailure.Unsupported(FileOperation.Write),
                FileFailure.Conflict(expected = ModificationStamp(1L), actual = ModificationStamp(2L)),
                FileFailure.Conflict(ModificationStamp(1L), null),
                FileFailure.Corrupt(HIDDEN), FileFailure.TimedOut(1.seconds), FileFailure.Unavailable(HIDDEN),
                FileFailure.Failed(cause),
                FileFailure.Incomplete(
                    operation = FileOperation.Delete,
                    completed = 1,
                    failures = emptyList(),
                    omitted = 0,
                    rollback = Rollback.NotPossible,
                ),
            )
            failures.forEach { failure ->
                failure.toString() shouldNotContain "‮"
                failure.toString() shouldNotContain "secret"
                failure shouldBe failure
                failure.hashCode() shouldBe failure.hashCode()
                (failure == FileFailure.NotFound) shouldBe (failure === FileFailure.NotFound)
            }
            FileFailure.Conflict(ModificationStamp(1L), null).toString() shouldBe "Conflict(expected=1, actual=none)"
            FileFailure.Failed(cause).toString() shouldBe "Failed(IllegalStateException)"
        }

        test("keep the first failures of a report and count the rest") {
            val path = Path.parse("memory://x")
            val many = List(
                FileSystemLimits.MAX_REPORTED_FAILURES + 1,
            ) { FileResult.Failure(path, FileFailure.NotFound) }
            val report = FileFailure.Incomplete(
                operation = FileOperation.Delete,
                completed = 0,
                failures = many,
                omitted = 1,
                rollback = Rollback.Failed,
            )
            report.failures.size shouldBe FileSystemLimits.MAX_REPORTED_FAILURES
            report.toString() shouldBe "Incomplete(Delete, completed=0, failures=65, rollback=Failed)"
            report shouldNotBe FileFailure.Incomplete(
                operation = FileOperation.Move,
                completed = 0,
                failures = many,
                omitted = 1,
                rollback = Rollback.Failed,
            )
        }

        test("order stamps") {
            (ModificationStamp(1L) < ModificationStamp(2L)) shouldBe true
            ModificationStamp(STAMP).toString() shouldBe "$STAMP"
            FileOperation.Read.isMutating shouldBe false
            FileOperation.Move.isMutating shouldBe true
        }
    }
})
