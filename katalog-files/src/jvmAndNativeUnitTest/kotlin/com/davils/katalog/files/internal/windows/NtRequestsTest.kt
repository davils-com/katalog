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

import com.davils.katalog.files.OpenOption
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val READ_ATTRIBUTES: Int = NtConstants.FILE_READ_ATTRIBUTES or NtConstants.SYNCHRONIZE
private const val SYNC: Int = NtConstants.FILE_SYNCHRONOUS_IO_NONALERT
private const val FILE: Int = NtConstants.FILE_NON_DIRECTORY_FILE or SYNC

private fun requestOf(vararg options: OpenOption): NtRequest =
    NtRequests.file(OpenRequest.of(options.toSet(), permissions = null))

class NtRequestsTest : FunSpec({
    context("opening files") {
        test("reads an existing file without following a link when asked not to") {
            val request = requestOf(OpenOption.Read, OpenOption.NoFollowLinks)

            request.access shouldBe (READ_ATTRIBUTES or NtConstants.FILE_READ_DATA)
            request.disposition shouldBe NtConstants.FILE_OPEN
            request.options shouldBe (FILE or NtConstants.FILE_OPEN_REPARSE_POINT)
            request.objectAttributes shouldBe 0
        }

        test("writes with every right of writing and creates when asked to") {
            val request = requestOf(OpenOption.Write, OpenOption.Create, OpenOption.Truncate)

            request.access shouldBe (
                READ_ATTRIBUTES or NtConstants.FILE_WRITE_DATA or NtConstants.FILE_APPEND_DATA or
                    NtConstants.FILE_WRITE_ATTRIBUTES
                )
            request.disposition shouldBe NtConstants.FILE_OPEN_IF
            request.options shouldBe FILE
        }

        test("appends without the right to write elsewhere") {
            val request = requestOf(OpenOption.Append, OpenOption.DataSync)

            request.access shouldBe
                (READ_ATTRIBUTES or NtConstants.FILE_APPEND_DATA or NtConstants.FILE_WRITE_ATTRIBUTES)
            request.options shouldBe (FILE or NtConstants.FILE_WRITE_THROUGH)
        }

        test("creates a new file exclusively, never through a link") {
            val request = requestOf(OpenOption.Write, OpenOption.CreateNew)

            request.disposition shouldBe NtConstants.FILE_CREATE
            request.options shouldBe (FILE or NtConstants.FILE_OPEN_REPARSE_POINT)
        }
    }

    context("other operations") {
        test("probes each mode with its right") {
            NtRequests.probe(AccessMode.Read).access shouldBe (NtConstants.FILE_READ_DATA or NtConstants.SYNCHRONIZE)
            NtRequests.probe(AccessMode.Execute).access shouldBe (NtConstants.FILE_EXECUTE or NtConstants.SYNCHRONIZE)
            NtRequests.probe(AccessMode.Write).options shouldBe SYNC
        }

        test("removes and links without following and creates links with their shape") {
            NtRequests.removal.access shouldBe (READ_ATTRIBUTES or NtConstants.DELETE)
            NtRequests.removal.options shouldBe (NtConstants.FILE_OPEN_REPARSE_POINT or SYNC)
            NtRequests.linkSource.options shouldBe (FILE or NtConstants.FILE_OPEN_REPARSE_POINT)
            NtRequests.newLink(isDirectory = true).options and NtConstants.FILE_DIRECTORY_FILE shouldBe
                NtConstants.FILE_DIRECTORY_FILE
            NtRequests.directory(isFollowingLinks = true).options shouldBe (NtConstants.FILE_DIRECTORY_FILE or SYNC)
        }
    }
})
