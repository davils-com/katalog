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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.files.FileError
import com.davils.katalog.local.LocalLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private val read: FileOperation = FileOperation.Read
private val denied: FileFailure = FileFailure.Unavailable(ProviderFailures.DENIED)
private val failedIo: FileFailure = FileFailure.Unavailable(ProviderFailures.INPUT_OUTPUT)

class ProviderFailuresTest : FunSpec({
    context("an error of the disk") {
        test("maps to the failure of the provider it stands for") {
            val expected = mapOf(
                FileError.NotFound to FileFailure.NotFound,
                FileError.AlreadyExists to FileFailure.AlreadyExists,
                FileError.NotDirectory to FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File),
                FileError.IsDirectory to FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory),
                FileError.NotEmpty to FileFailure.NotEmpty,
                FileError.NotLink to FileFailure.WrongKind(expected = FileKind.SymbolicLink, actual = FileKind.Other),
                FileError.AccessDenied to denied,
                FileError.LinkLoop to FileFailure.ConfinementBreach,
                FileError.Locked to FileFailure.Locked,
                FileError.Busy to FileFailure.Locked,
                FileError.NoSpace to FileFailure.LimitExceeded(limit = FileLimit.StorageSpace, actual = 0, allowed = 0),
                FileError.ReadOnlyStore to denied,
                FileError.CrossDevice to failedIo,
                FileError.NameTooLong to FileFailure.Unsupported(read),
                FileError.InvalidPath to FileFailure.Unsupported(read),
                FileError.ConfinementBreach to FileFailure.ConfinementBreach,
                FileError.MalformedText to failedIo,
                FileError.LimitExceeded to FileFailure.LimitExceeded(
                    limit = FileLimit.Entries,
                    actual = LocalLimits.MAX_DIRECTORY_ENTRIES + 1L,
                    allowed = LocalLimits.MAX_DIRECTORY_ENTRIES.toLong(),
                ),
                FileError.Timeout to FileFailure.Locked,
                FileError.Closed to ProviderFailures.closed,
                FileError.Unsupported to FileFailure.Unsupported(read),
                FileError.Failed to failedIo,
            )

            FileError.entries.associateWith { error -> ProviderFailures.of(error, read) } shouldBe expected
        }

        test("of a full disk names what was attempted and what was written") {
            val write = FileOperation.Write
            val full = ProviderFailures.full(error = FileError.NoSpace, operation = write, attempted = 9, written = 4)
            val other = ProviderFailures.full(error = FileError.Failed, operation = write, attempted = 9, written = 4)

            full shouldBe FileFailure.LimitExceeded(limit = FileLimit.StorageSpace, actual = 9, allowed = 4)
            other shouldBe failedIo
        }

        test("becomes a failed result") {
            ProviderFailures.failed<Int>(ProviderFailures.loop) shouldBe ProviderResult.Failure(ProviderFailures.loop)
        }
    }
})
