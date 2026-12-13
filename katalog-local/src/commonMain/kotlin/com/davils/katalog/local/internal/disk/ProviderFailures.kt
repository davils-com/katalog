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

internal object ProviderFailures {
    const val CLOSED: String = "closed"
    const val DENIED: String = "denied by the operating system"
    const val LOOP: String = "too many links"
    const val INPUT_OUTPUT: String = "input or output failed"
    const val NO_WATCH: String = "no watch can start"

    val closed: FileFailure = FileFailure.Unavailable(CLOSED)

    val loop: FileFailure = FileFailure.Unavailable(LOOP)

    private val denied: FileFailure = FileFailure.Unavailable(DENIED)

    private val failedIo: FileFailure = FileFailure.Unavailable(INPUT_OUTPUT)

    private val fixed: Map<FileError, FileFailure> = mapOf(
        FileError.NotFound to FileFailure.NotFound,
        FileError.AlreadyExists to FileFailure.AlreadyExists,
        FileError.NotDirectory to FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File),
        FileError.IsDirectory to FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory),
        FileError.NotEmpty to FileFailure.NotEmpty,
        FileError.NotLink to FileFailure.WrongKind(expected = FileKind.SymbolicLink, actual = FileKind.Other),
        FileError.AccessDenied to denied,
        FileError.ReadOnlyStore to denied,
        FileError.ConfinementBreach to FileFailure.ConfinementBreach,
        FileError.LinkLoop to FileFailure.ConfinementBreach,
        FileError.LimitExceeded to FileFailure.LimitExceeded(
            limit = FileLimit.Entries,
            actual = LocalLimits.MAX_DIRECTORY_ENTRIES + 1L,
            allowed = LocalLimits.MAX_DIRECTORY_ENTRIES.toLong(),
        ),
        FileError.NoSpace to FileFailure.LimitExceeded(limit = FileLimit.StorageSpace, actual = 0, allowed = 0),
        FileError.Locked to FileFailure.Locked,
        FileError.Busy to FileFailure.Locked,
        FileError.Timeout to FileFailure.Locked,
        FileError.Closed to closed,
        FileError.CrossDevice to failedIo,
        FileError.MalformedText to failedIo,
        FileError.Failed to failedIo,
    )

    fun of(error: FileError, operation: FileOperation): FileFailure = fixed[error] ?: FileFailure.Unsupported(operation)

    fun full(error: FileError, operation: FileOperation, attempted: Long, written: Long): FileFailure {
        val full = FileFailure.LimitExceeded(limit = FileLimit.StorageSpace, actual = attempted, allowed = written)
        return full.takeIf { error == FileError.NoSpace } ?: of(error, operation)
    }

    fun <T> failed(failure: FileFailure): ProviderResult<T> = ProviderResult.Failure(failure)
}
