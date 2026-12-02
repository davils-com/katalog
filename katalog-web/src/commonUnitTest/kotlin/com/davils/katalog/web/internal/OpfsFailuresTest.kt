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

package com.davils.katalog.web.internal

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.web.WebLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class OpfsFailuresTest : FunSpec({
    context("a failure of the browser") {
        test("maps to a failure of the file system") {
            val expected = mapOf(
                BrowserFailure.Unavailable to FileFailure.Unavailable(OpfsFailures.NO_FILE_SYSTEM),
                BrowserFailure.NotFound to FileFailure.NotFound,
                BrowserFailure.TypeMismatch to FileFailure.NotFound,
                BrowserFailure.InvalidName to FileFailure.Unsupported(FileOperation.Read),
                BrowserFailure.QuotaExceeded to FileFailure.LimitExceeded(
                    FileLimit.StorageSpace,
                    actual = 0,
                    allowed = 0,
                ),
                BrowserFailure.NoModificationAllowed to FileFailure.Locked,
                BrowserFailure.InvalidModification to FileFailure.NotEmpty,
                BrowserFailure.InvalidState to FileFailure.Unavailable(OpfsFailures.INTERRUPTED),
                BrowserFailure.NotAllowed to FileFailure.Unavailable(OpfsFailures.DENIED),
                BrowserFailure.Security to FileFailure.Unavailable(OpfsFailures.DENIED),
                BrowserFailure.Aborted to FileFailure.Unavailable(OpfsFailures.INTERRUPTED),
                BrowserFailure.Busy to FileFailure.Locked,
                BrowserFailure.TooLarge to FileFailure.LimitExceeded(
                    limit = FileLimit.Entries,
                    actual = WebLimits.MAX_DIRECTORY_ENTRIES + 1L,
                    allowed = WebLimits.MAX_DIRECTORY_ENTRIES.toLong(),
                ),
                BrowserFailure.Changed to FileFailure.Unavailable(OpfsFailures.CHANGED),
                BrowserFailure.Failed to FileFailure.Unavailable(OpfsFailures.BROWSER_FAILED),
            )

            BrowserFailure.entries.forEach { failure ->
                OpfsFailures.fileFailureOf(failure, FileOperation.Read) shouldBe expected.getValue(failure)
            }
        }

        test("of a mismatched type takes the failure of its context") {
            val wrongKind = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
            val mismatch = BrowserResult.Failed(BrowserFailure.TypeMismatch)

            OpfsFailures.provided(mismatch, FileOperation.Read, wrongKind) shouldBe ProviderResult.Failure(wrongKind)
            OpfsFailures.provided(BrowserResult.Ok(1), FileOperation.Read) shouldBe ProviderResult.Success(1)
        }
    }
})
