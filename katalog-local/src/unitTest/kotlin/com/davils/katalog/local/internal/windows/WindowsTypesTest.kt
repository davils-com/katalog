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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.OpenMode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val GREETING: String = "Grüße"
private const val SID: String = "S-1-5-21-1-2-3-1001"
private const val ARCHIVE: Int = 0x20
private const val OTHER_TAG: Int = 0x8000_0013.toInt()

private fun statOf(attributes: Int, tag: Int = 0): WindowsStat =
    WindowsStat(attributes = attributes, reparseTag = tag, size = 0, modifiedMillis = 0)

class WindowsTypesTest : FunSpec({
    context("a Win32 error") {
        test("maps to the failure it stands for and to a failure of input and output otherwise") {
            WindowsErrors.of(code = 2) shouldBe HostFailure.NotFound
            WindowsErrors.of(code = 5) shouldBe HostFailure.AccessDenied
            WindowsErrors.of(code = 4395) shouldBe HostFailure.Confinement
            WindowsErrors.of(code = 39) shouldBe HostFailure.NoSpace
            WindowsErrors.of(code = 112) shouldBe HostFailure.NoSpace
            WindowsErrors.of(code = 1295) shouldBe HostFailure.NoSpace
            WindowsErrors.of(code = 9999) shouldBe HostFailure.Io
        }
    }

    context("wide text") {
        test("is written as UTF-16 and read back") {
            val text = WideText.of(GREETING)

            text.length shouldBe GREETING.length
            WideText.decode(text.buffer, offset = 0, characters = text.length) shouldBe GREETING
            WideText.of("").buffer.capacity() shouldBe Char.SIZE_BYTES
        }
    }

    context("the descriptor for the owner only") {
        test("grants the user and the system, inherited only by a directory") {
            OwnerOnlyDescriptor.of(SID, isDirectory = false) shouldBe "D:P(A;;FA;;;$SID)(A;;FA;;;SY)"
            OwnerOnlyDescriptor.of(SID, isDirectory = true) shouldBe "D:P(A;OICI;FA;;;$SID)(A;OICI;FA;;;SY)"
        }

        test("refuses everything that is no security identifier") {
            listOf(
                "",
                "S-1-",
                "X-1-5",
                "S-1-5-x",
                "S-1-5--1",
                "S-1-5-)(A;;FA;;;WD",
                "S-1-" + "1".repeat(n = 200),
            ).forEach { text ->
                OwnerOnlyDescriptor.of(text, isDirectory = false) shouldBe null
            }
        }
    }

    context("a stat") {
        test("tells a link from a directory and a file") {
            statOf(
                WindowsConstants.ATTRIBUTE_REPARSE_POINT,
                tag = WindowsConstants.TAG_SYMLINK,
            ).kind shouldBe NodeKind.SymbolicLink
            statOf(WindowsConstants.ATTRIBUTE_REPARSE_POINT, tag = OTHER_TAG).kind shouldBe NodeKind.File
            statOf(attributes = 0, tag = WindowsConstants.TAG_SYMLINK).kind shouldBe NodeKind.File
            statOf(WindowsConstants.ATTRIBUTE_DIRECTORY).kind shouldBe NodeKind.Directory
        }

        test("grants the owner what the read-only attribute allows") {
            statOf(WindowsConstants.ATTRIBUTE_READONLY).toAttributes(null).permissions shouldBe
                setOf(HostPermission.OwnerRead)
            statOf(WindowsConstants.ATTRIBUTE_DIRECTORY).toAttributes(null).permissions shouldBe
                HostPermission.ownerOnlyDirectory
        }

        test("sets and clears the read-only attribute") {
            val stat = statOf(ARCHIVE)

            stat.withReadOnly(true) shouldBe (ARCHIVE or WindowsConstants.ATTRIBUTE_READONLY)
            statOf(ARCHIVE or WindowsConstants.ATTRIBUTE_READONLY).withReadOnly(false) shouldBe ARCHIVE
        }
    }

    context("requests") {
        test("open a file with the disposition of its mode and remove what they are asked to") {
            Requests.file(OpenMode.Read).disposition shouldBe WindowsConstants.FILE_OPEN
            val writing = Requests.file(OpenMode.ReadWrite)
            writing.access and WindowsConstants.FILE_WRITE_DATA shouldBe WindowsConstants.FILE_WRITE_DATA
            Requests.file(OpenMode.CreateNew).disposition shouldBe WindowsConstants.FILE_CREATE
            Requests.file(OpenMode.OpenOrCreate).disposition shouldBe WindowsConstants.FILE_OPEN_IF
            Requests.removal(NodeKind.Directory).options and WindowsConstants.FILE_DIRECTORY_FILE shouldBe
                WindowsConstants.FILE_DIRECTORY_FILE
            Requests.removal(NodeKind.SymbolicLink).options and WindowsConstants.FILE_NON_DIRECTORY_FILE shouldBe 0
        }

        test("pack the disposition and the object attributes into one value") {
            OpenRequest(
                access = 0,
                disposition = WindowsConstants.FILE_CREATE,
                options = 0,
                objectAttributes = WindowsConstants.OBJ_DONT_REPARSE,
            ).flags shouldBe (WindowsConstants.FILE_CREATE or (WindowsConstants.OBJ_DONT_REPARSE shl Byte.SIZE_BITS))
        }
    }
})
