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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.valueOrNull

internal object ProviderFailures {
    const val CLOSED: String = "closed"
    const val DENIED: String = "denied by the operating system"
    const val LOOP: String = "too many links"
    const val INPUT_OUTPUT: String = "input or output failed"
    const val NO_WATCH: String = "no watch can start"

    private val kindFailures: Set<HostFailure> =
        setOf(HostFailure.NotDirectory, HostFailure.IsDirectory, HostFailure.WrongKind)

    val closed: FileFailure = FileFailure.Unavailable(CLOSED)

    private val fixed: Map<HostFailure, FileFailure> = mapOf(
        HostFailure.NotFound to FileFailure.NotFound,
        HostFailure.AlreadyExists to FileFailure.AlreadyExists,
        HostFailure.NotDirectory to FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File),
        HostFailure.IsDirectory to FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory),
        HostFailure.WrongKind to FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Other),
        HostFailure.NotEmpty to FileFailure.NotEmpty,
        HostFailure.AccessDenied to FileFailure.Unavailable(DENIED),
        HostFailure.Confinement to FileFailure.ConfinementBreach,
        HostFailure.LinkLoop to FileFailure.Unavailable(LOOP),
        HostFailure.TooLarge to FileFailure.LimitExceeded(
            limit = FileLimit.Entries,
            actual = LocalLimits.MAX_DIRECTORY_ENTRIES + 1L,
            allowed = LocalLimits.MAX_DIRECTORY_ENTRIES.toLong(),
        ),
        HostFailure.Limit to FileFailure.Overloaded,
        HostFailure.NoSpace to FileFailure.LimitExceeded(limit = FileLimit.StorageSpace, actual = 0, allowed = 0),
        HostFailure.Busy to FileFailure.Locked,
        HostFailure.Timeout to FileFailure.Locked,
        HostFailure.Closed to closed,
        HostFailure.Io to FileFailure.Unavailable(INPUT_OUTPUT),
    )

    fun of(failure: HostFailure, operation: FileOperation): FileFailure =
        fixed[failure] ?: FileFailure.Unsupported(operation)

    fun kinded(
        host: LocalHost,
        names: List<String>,
        failure: HostFailure,
        operation: FileOperation,
        expected: FileKind,
    ): FileFailure {
        if (failure !in kindFailures) return of(failure, operation)
        val actual = host.stat(names, followsLinks = false).valueOrNull()?.kind
        return FileFailure.WrongKind(
            expected = expected,
            actual = actual?.let(ProviderConversions::kindOf) ?: FileKind.Other,
        )
    }

    fun <T> failed(failure: FileFailure): ProviderResult<T> = ProviderResult.Failure(failure)

    fun <T> resultOf(result: HostResult<T>, operation: FileOperation): ProviderResult<T> = when (result) {
        is HostResult.Ok -> ProviderResult.Success(result.value)
        is HostResult.Failed -> ProviderResult.Failure(of(result.failure, operation))
    }
}
