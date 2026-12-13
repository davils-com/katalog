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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.knot.platform.HostSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.instanceOf
import java.util.concurrent.atomic.AtomicInteger

private const val INTERRUPTED: Long = -4
private const val MISSING: Long = -2
private const val ATTEMPTS: Int = 65
private const val THIRD: Int = 3
private const val VALUE: Long = 7
private const val DOUBLED: Long = 14
private const val NOT_FOUND: Int = 2
private const val HANDLE: Long = 3
private const val NOT_EMPTY: Long = -66

class PosixPlatformTest : FunSpec({
    val linux = checkNotNull(PosixPlatform.of(HostSystem.Linux))
    val macos = checkNotNull(PosixPlatform.of(HostSystem.MacOs))

    context("choosing the platform") {
        test("knows the traits of Linux and macOS") {
            linux.renameRefusals shouldBe setOf(LinuxErrnos.EINVAL, LinuxErrnos.ENOSYS)
            linux.isInotify shouldBe true
            linux.isFullSync shouldBe false
            linux.isFsEvents shouldBe false
            macos.renameRefusals shouldBe emptySet()
            macos.isInotify shouldBe false
            macos.isFullSync shouldBe true
            macos.isFsEvents shouldBe true
        }

        test("has no platform for any other system") {
            listOf(
                HostSystem.Windows,
                HostSystem.Android,
                HostSystem.Ios,
                HostSystem.ChromeOs,
                HostSystem.FreeBsd,
                HostSystem.Unknown,
            ).mapNotNull(PosixPlatform::of) shouldBe emptyList()
        }
    }

    context("calling the library") {
        test("repeats an interrupted call until it completes") {
            val calls = AtomicInteger()
            linux.retried { INTERRUPTED.takeIf { calls.incrementAndGet() < THIRD } ?: 1 } shouldBe 1
            calls.get() shouldBe THIRD
        }

        test("gives up after a bounded number of interruptions") {
            val calls = AtomicInteger()
            linux.retried {
                calls.incrementAndGet()
                INTERRUPTED
            } shouldBe INTERRUPTED
            calls.get() shouldBe ATTEMPTS
        }

        test("decodes values and negated errnos") {
            val missing = linux.checked({ MISSING }) { value -> value } as Raw.Failed

            (linux.checked({ VALUE }) { value -> value * 2 } as Raw.Ok).value shouldBe DOUBLED
            missing.error shouldBe FileError.NotFound
            missing.code shouldBe NOT_FOUND
            (linux.handle { HANDLE } as Raw.Ok).value shouldBe HANDLE.toInt()
            linux.unit { 0 } shouldBe instanceOf<Raw.Ok<Unit>>()
            linux.codeOf(MISSING) shouldBe NOT_FOUND
            linux.codeOf(Long.MIN_VALUE) shouldBe Int.MAX_VALUE
            linux.codeOf(1) shouldBe 0
            macos.failed(NOT_EMPTY).error shouldBe FileError.NotEmpty
        }
    }
})
