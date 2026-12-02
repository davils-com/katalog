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
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.fixture.INNER
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.hostOf
import com.davils.katalog.local.internal.host.fixture.posixRoot
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private val read: FileOperation = FileOperation.Read

class ProviderFailuresTest : FunSpec({
    context("a failure of the host") {
        test("maps to the failure of the provider it stands for") {
            val expected = mapOf(
                HostFailure.NotFound to FileFailure.NotFound,
                HostFailure.AlreadyExists to FileFailure.AlreadyExists,
                HostFailure.NotDirectory to FileFailure.WrongKind(
                    expected = FileKind.Directory,
                    actual = FileKind.File,
                ),
                HostFailure.IsDirectory to FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory),
                HostFailure.WrongKind to FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Other),
                HostFailure.NotEmpty to FileFailure.NotEmpty,
                HostFailure.AccessDenied to FileFailure.Unavailable(ProviderFailures.DENIED),
                HostFailure.Confinement to FileFailure.ConfinementBreach,
                HostFailure.InvalidName to FileFailure.Unsupported(read),
                HostFailure.InvalidArgument to FileFailure.Unsupported(read),
                HostFailure.Unsupported to FileFailure.Unsupported(read),
                HostFailure.LinkLoop to FileFailure.Unavailable(ProviderFailures.LOOP),
                HostFailure.TooLarge to FileFailure.LimitExceeded(
                    limit = FileLimit.Entries,
                    actual = LocalLimits.MAX_DIRECTORY_ENTRIES + 1L,
                    allowed = LocalLimits.MAX_DIRECTORY_ENTRIES.toLong(),
                ),
                HostFailure.Limit to FileFailure.Overloaded,
                HostFailure.NoSpace to FileFailure.LimitExceeded(
                    limit = FileLimit.StorageSpace,
                    actual = 0,
                    allowed = 0,
                ),
                HostFailure.Busy to FileFailure.Locked,
                HostFailure.Timeout to FileFailure.Locked,
                HostFailure.Closed to ProviderFailures.closed,
                HostFailure.Io to FileFailure.Unavailable(ProviderFailures.INPUT_OUTPUT),
            )

            HostFailure.entries.associateWith { failure -> ProviderFailures.of(failure, read) } shouldBe expected
            ProviderFailures.resultOf(HostFailure.Io.failed(), read).failureOf() shouldBe expected[HostFailure.Io]
            ProviderFailures.resultOf(HostResult.Ok(1), read).valueOf() shouldBe 1
        }

        test("of a mismatched kind names the kind the path holds") {
            val disk = MemoryDisk()
            disk.directory(disk.root(posixRoot), INNER)
            val host = hostOf(disk)

            val directory = ProviderFailures.kinded(
                host = host,
                names = listOf(INNER),
                failure = HostFailure.IsDirectory,
                operation = read,
                expected = FileKind.File,
            )
            val missing = ProviderFailures.kinded(
                host = host,
                names = listOf("x"),
                failure = HostFailure.WrongKind,
                operation = read,
                expected = FileKind.File,
            )
            val other = ProviderFailures.kinded(
                host = host,
                names = listOf(INNER),
                failure = HostFailure.Io,
                operation = read,
                expected = FileKind.File,
            )

            directory shouldBe FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
            missing shouldBe FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Other)
            other shouldBe FileFailure.Unavailable(ProviderFailures.INPUT_OUTPUT)
        }
    }
})
