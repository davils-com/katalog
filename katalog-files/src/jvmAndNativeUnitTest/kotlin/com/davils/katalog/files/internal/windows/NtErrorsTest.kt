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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll

private const val UNKNOWN: Int = 9_999

class NtErrorsTest : FunSpec({
    context("mapping codes") {
        test("maps the codes of Windows to the errors of the disk") {
            val expected = mapOf(
                NtErrors.ERROR_FILE_NOT_FOUND to FileError.NotFound,
                NtErrors.ERROR_PATH_NOT_FOUND to FileError.NotFound,
                NtErrors.ERROR_FILE_EXISTS to FileError.AlreadyExists,
                NtErrors.ERROR_DIRECTORY to FileError.NotDirectory,
                NtErrors.ERROR_DIRECTORY_NOT_SUPPORTED to FileError.IsDirectory,
                NtErrors.ERROR_DIR_NOT_EMPTY to FileError.NotEmpty,
                NtErrors.ERROR_NOT_A_REPARSE_POINT to FileError.NotLink,
                NtErrors.ERROR_ACCESS_DENIED to FileError.AccessDenied,
                NtErrors.ERROR_CANT_ACCESS_FILE to FileError.LinkLoop,
                NtErrors.ERROR_STOPPED_ON_SYMLINK to FileError.LinkLoop,
                NtErrors.ERROR_REPARSE_POINT_ENCOUNTERED to FileError.LinkLoop,
                NtErrors.ERROR_LOCK_VIOLATION to FileError.Locked,
                NtErrors.ERROR_SHARING_VIOLATION to FileError.Busy,
                NtErrors.ERROR_DISK_FULL to FileError.NoSpace,
                NtErrors.ERROR_WRITE_PROTECT to FileError.ReadOnlyStore,
                NtErrors.ERROR_NOT_SAME_DEVICE to FileError.CrossDevice,
                NtErrors.ERROR_FILENAME_EXCED_RANGE to FileError.NameTooLong,
                NtErrors.ERROR_INVALID_NAME to FileError.InvalidPath,
                NtErrors.ERROR_INVALID_HANDLE to FileError.Closed,
                NtErrors.ERROR_NOT_SUPPORTED to FileError.Unsupported,
                NtErrors.ERROR_NO_MORE_FILES to FileError.Failed,
                UNKNOWN to FileError.Failed,
            )

            expected.forEach { [code, error] -> NtErrors.errorOf(code) shouldBe error }
        }
    }

    context("decoding results") {
        test("keeps a value and the code of a failure") {
            NtErrors.decoded(result = 0).ok() shouldBe 0L
            val failed = NtErrors.decoded(-NtErrors.ERROR_ACCESS_DENIED.toLong()).shouldBeInstanceOf<Raw.Failed>()
            failed.error shouldBe FileError.AccessDenied
            failed.code shouldBe NtErrors.ERROR_ACCESS_DENIED
            NtErrors.unit(-NtErrors.ERROR_DISK_FULL.toLong()) shouldFailWith FileError.NoSpace
        }

        test("bounds the code of any result") {
            NtErrors.codeOf(Long.MIN_VALUE) shouldBe Int.MAX_VALUE
            NtErrors.codeOf(Long.MAX_VALUE) shouldBe 0
            checkAll(Arb.long()) { result ->
                val code = NtErrors.codeOf(result)

                (code >= 0 && (result < 0 || code == 0)) shouldBe true
            }
        }
    }
})
