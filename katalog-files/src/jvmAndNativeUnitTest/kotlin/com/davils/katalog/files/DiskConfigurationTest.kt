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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.FakeBackend
import com.davils.kore.core.size.bytes
import com.davils.kore.core.size.mebibytes
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val OWNER_ONLY_FILE_MODE: Int = 0x180
private const val COMMON_DIRECTORY_MODE: Int = 0x1ED

class DiskConfigurationTest : FunSpec({
    context("the limits") {
        test("default to the documented values") {
            val configuration = disk().configuration
            val limits = configuration.limits

            limits.maxReadSize shouldBe DiskLimits.DEFAULT_MAX_READ_SIZE.bytes
            limits.maxReadSize shouldBe 64.mebibytes
            limits.maxListEntries shouldBe DiskLimits.DEFAULT_MAX_LIST_ENTRIES
            limits.maxWalkDepth shouldBe DiskLimits.DEFAULT_MAX_WALK_DEPTH
            limits.maxWalkEntries shouldBe DiskLimits.DEFAULT_MAX_WALK_ENTRIES
            limits.maxLineLength shouldBe DiskLimits.DEFAULT_MAX_LINE_LENGTH.bytes
            limits.watchCapacity shouldBe DiskLimits.DEFAULT_WATCH_CAPACITY
            limits shouldBe DiskLimits.DEFAULT
            limits.hashCode() shouldBe DiskLimits.DEFAULT.hashCode()
            limits.toString() shouldStartWith "DiskLimits("
            configuration.locks shouldBe LockPolicy.DEFAULT
            configuration.locks.timeout shouldBe 30.seconds
            configuration.locks.hashCode() shouldBe LockPolicy.DEFAULT.hashCode()
            configuration.locks.toString() shouldStartWith "LockPolicy("
            configuration.native shouldBe NativeUse.Prefer
            configuration shouldBe disk().configuration
            configuration.hashCode() shouldBe disk().configuration.hashCode()
            configuration.toString() shouldStartWith "DiskConfiguration("
            val builder = DiskBuilder(EmptyCoroutineContext)
            builder.native = NativeUse.Never
            val never = builder.build()
            configuration shouldNotBe never
        }

        test("accept the bounds and refuse a value past them") {
            val widest = Disk(EmptyCoroutineContext) {
                limits {
                    maxReadSize = DiskLimits.MAX_READ_SIZE.bytes
                    maxListEntries = DiskLimits.MAX_LIST_ENTRIES
                    maxWalkDepth = DiskLimits.MAX_WALK_DEPTH
                    maxWalkEntries = DiskLimits.MAX_WALK_ENTRIES
                    maxLineLength = DiskLimits.MAX_LINE_LENGTH.bytes
                    watchCapacity = DiskLimits.MAX_WATCH_CAPACITY
                }
            }
            widest.configuration.limits.watchCapacity shouldBe DiskLimits.MAX_WATCH_CAPACITY

            val refused = shouldThrow<ValidationException> {
                disk {
                    limits {
                        maxListEntries = 0
                        maxWalkDepth = DiskLimits.MAX_WALK_DEPTH + 1
                    }
                }
            }
            val codes = refused.report.violations.map { violation -> violation.code }
            codes shouldBe listOf(DiskViolationCodes.LIMIT_OUT_OF_RANGE, DiskViolationCodes.LIMIT_OUT_OF_RANGE)
        }

        test("refuse a lock timing that is not positive or polls longer than it waits") {
            listOf(
                Duration.ZERO to 1.seconds,
                1.seconds to 2.seconds,
                1.seconds to Duration.ZERO,
            ).forEach { [timeout, interval] ->
                val refused = shouldThrow<ValidationException> {
                    disk {
                        locks {
                            this.timeout = timeout
                            pollInterval = interval
                        }
                    }
                }
                refused.report.violations
                    .single()
                    .code shouldBe DiskViolationCodes.INVALID_LOCK_TIMING
            }
        }

        test("take the time source of a test") {
            val source = TestTimeSource()

            disk { timeSource = source }.configuration.timeSource shouldBe source
        }
    }

    context("the use of the native library") {
        test("prefers the platform, requires a native backend and never uses one when asked") {
            val native = FakeBackend(style = PathStyle.current)
            val jdk = FakeBackend(style = PathStyle.current, backend = FilesBackend.Jdk)
            val withFallback = FakeBackend(style = PathStyle.current, fallback = jdk)

            selectedBackend(native, NativeUse.Prefer) shouldBe native
            selectedBackend(native, NativeUse.Require) shouldBe native
            selectedBackend(jdk, NativeUse.Never) shouldBe jdk
            selectedBackend(withFallback, NativeUse.Never) shouldBe jdk
            val required = shouldThrow<FileException> { selectedBackend(jdk, NativeUse.Require) }
            required.error shouldBe FileError.Unsupported
            required.operation shouldBe FileOperation.Configure
            shouldThrow<FileException> { selectedBackend(native, NativeUse.Never) }.remedy shouldContain "Prefer"
        }
    }

    context("the values") {
        test("convert permissions to modes and back") {
            PosixPermission.modeOf(PosixPermission.OWNER_ONLY_FILE) shouldBe OWNER_ONLY_FILE_MODE
            permissions(COMMON_DIRECTORY_MODE).toString() shouldBe "rwxr-xr-x"
            Permissions.of(PosixPermission.of(COMMON_DIRECTORY_MODE)) shouldBe permissions(COMMON_DIRECTORY_MODE)
        }

        test("compare keys and events by value") {
            FileKey("1:2") shouldBe FileKey("1:2")
            FileKey("1:2").hashCode() shouldBe FileKey("1:2").hashCode()
            FileKey("1:2").toString() shouldBe "FileKey(1:2)"
            val path = FilePath.parse("a")
            listOf<(FilePath) -> WatchEvent>(
                { WatchEvent.Created(it) },
                { WatchEvent.Deleted(it) },
                { WatchEvent.Modified(it) },
                { WatchEvent.Overflow(it) },
                { WatchEvent.Moved(from = FilePath.parse("b"), path = it) },
            ).forEach { create ->
                create(path) shouldBe create(path)
                create(path).hashCode() shouldBe create(path).hashCode()
                create(path).toString() shouldContain "\"a\""
            }
        }
    }
})
