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
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.web.WebLimits

internal object OpfsFailures {
    const val CLOSED: String = "closed"
    const val NO_FILE_SYSTEM: String = "no origin private file system"
    const val CHANGED: String = "the file changed while it was read"
    const val DENIED: String = "the browser denied the access"
    const val INTERRUPTED: String = "the browser interrupted the operation"
    const val BROWSER_FAILED: String = "the browser failed"

    val closed: FileFailure = FileFailure.Unavailable(CLOSED)

    fun fileFailureOf(failure: BrowserFailure, operation: FileOperation): FileFailure = when (failure) {
        BrowserFailure.Unavailable -> {
            FileFailure.Unavailable(NO_FILE_SYSTEM)
        }

        BrowserFailure.NotFound, BrowserFailure.TypeMismatch -> {
            FileFailure.NotFound
        }

        BrowserFailure.InvalidName -> {
            FileFailure.Unsupported(operation)
        }

        BrowserFailure.QuotaExceeded -> {
            quotaExceeded(actual = 0, allowed = 0)
        }

        BrowserFailure.NoModificationAllowed, BrowserFailure.Busy -> {
            FileFailure.Locked
        }

        BrowserFailure.InvalidModification -> {
            FileFailure.NotEmpty
        }

        BrowserFailure.NotAllowed, BrowserFailure.Security -> {
            FileFailure.Unavailable(DENIED)
        }

        BrowserFailure.InvalidState, BrowserFailure.Aborted -> {
            FileFailure.Unavailable(INTERRUPTED)
        }

        BrowserFailure.TooLarge -> {
            FileFailure.LimitExceeded(
                limit = FileLimit.Entries,
                actual = WebLimits.MAX_DIRECTORY_ENTRIES + 1L,
                allowed = WebLimits.MAX_DIRECTORY_ENTRIES.toLong(),
            )
        }

        BrowserFailure.Changed -> {
            FileFailure.Unavailable(CHANGED)
        }

        BrowserFailure.Failed -> {
            FileFailure.Unavailable(BROWSER_FAILED)
        }
    }

    fun quotaExceeded(actual: Long, allowed: Long): FileFailure =
        FileFailure.LimitExceeded(limit = FileLimit.StorageSpace, actual = actual, allowed = allowed)

    fun <T> provided(
        result: BrowserResult<T>,
        operation: FileOperation,
        typeMismatch: FileFailure = FileFailure.NotFound,
    ): ProviderResult<T> = when (result) {
        is BrowserResult.Ok -> ProviderResult.Success(result.value)
        is BrowserResult.Failed -> ProviderResult.Failure(failureOf(result.failure, operation, typeMismatch))
    }

    fun failureOf(failure: BrowserFailure, operation: FileOperation, typeMismatch: FileFailure): FileFailure =
        typeMismatch.takeIf { failure == BrowserFailure.TypeMismatch } ?: fileFailureOf(failure, operation)
}
