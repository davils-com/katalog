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

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val OWNER_ONLY_FILE_MODE: Int = 0x180
private const val COMMON_DIRECTORY_MODE: Int = 0x1ED

class LocalFilesConfigurationTest : FunSpec({
    context("the limits") {
        test("default to the documented values") {
            val configuration = files().configuration

            configuration.maxReadSize shouldBe FilesLimits.DEFAULT_MAX_READ_SIZE
            configuration.maxListEntries shouldBe FilesLimits.DEFAULT_MAX_LIST_ENTRIES
            configuration.maxWalkDepth shouldBe FilesLimits.DEFAULT_MAX_WALK_DEPTH
            configuration.maxWalkEntries shouldBe FilesLimits.DEFAULT_MAX_WALK_ENTRIES
            configuration.watchCapacity shouldBe FilesLimits.DEFAULT_WATCH_CAPACITY
            configuration shouldBe files().configuration
            configuration.hashCode() shouldBe files().configuration.hashCode()
            configuration.toString() shouldStartWith "LocalFilesConfiguration("
        }

        test("accept the bounds and refuse a value past them") {
            localFiles(EmptyCoroutineContext) {
                maxReadSize = FilesLimits.MAX_READ_SIZE
                maxListEntries = FilesLimits.MAX_LIST_ENTRIES
                maxWalkDepth = FilesLimits.MAX_WALK_DEPTH
                maxWalkEntries = FilesLimits.MAX_WALK_ENTRIES
                watchCapacity = FilesLimits.MAX_WATCH_CAPACITY
            }.configuration.watchCapacity shouldBe FilesLimits.MAX_WATCH_CAPACITY

            val refused = shouldThrow<ValidationException> {
                files {
                    maxListEntries = 0
                    maxWalkDepth = FilesLimits.MAX_WALK_DEPTH + 1
                }
            }
            val codes = refused.report.violations.map { violation -> violation.code }
            codes shouldBe listOf(FilesViolationCodes.LIMIT_OUT_OF_RANGE, FilesViolationCodes.LIMIT_OUT_OF_RANGE)
        }

        test("refuse a lock timing that is not positive or polls longer than it waits") {
            listOf(
                Duration.ZERO to 1.seconds,
                1.seconds to 2.seconds,
                1.seconds to Duration.ZERO,
            ).forEach { [timeout, interval] ->
                val refused = shouldThrow<ValidationException> {
                    files {
                        lockTimeout = timeout
                        lockPollInterval = interval
                    }
                }
                refused.report.violations
                    .single()
                    .code shouldBe FilesViolationCodes.INVALID_LOCK_TIMING
            }
        }
    }

    context("the results") {
        test("compare by value and throw a failure with an escaped path") {
            val path = FilePath.parse("a\u0007b")
            val failure = FilesResult.Failure(error = FileError.NotFound, path = path, systemCode = 2)
            val success = FilesResult.Success(CONTENT)

            val same = FilesResult.Failure(error = FileError.NotFound, path = path, systemCode = 2)
            val anonymous = FilesResult.Failure(error = FileError.Failed, path = null, systemCode = null)
            failure shouldBe same
            failure.hashCode() shouldBe same.hashCode()
            failure.toString() shouldContain "NotFound"
            anonymous.toString() shouldContain "none"
            success shouldBe FilesResult.Success(CONTENT)
            success.hashCode() shouldBe CONTENT.hashCode()
            success.toString() shouldBe "Success(String)"
            success.getOrNull() shouldBe CONTENT
            success.errorOrNull() shouldBe null
            failure.getOrNull() shouldBe null
            success.map { text -> text.length }.getOrThrow() shouldBe CONTENT.length
            failure.map { CONTENT }.errorOrNull() shouldBe FileError.NotFound

            val thrown = shouldThrow<FilesException> { failure.getOrThrow() }
            thrown.error shouldBe FileError.NotFound
            thrown.path shouldBe path
            thrown.systemCode shouldBe 2
            val message = thrown.message.orEmpty()
            message shouldContain "NotFound"
            message.contains('\u0007') shouldBe false
            shouldThrow<FilesException> { anonymous.getOrThrow() }.message shouldBe "The operation failed with Failed"
        }
    }

    context("the values") {
        test("convert permissions to modes and back") {
            PosixPermission.modeOf(PosixPermission.OWNER_ONLY_FILE) shouldBe OWNER_ONLY_FILE_MODE
            PosixPermission.of(COMMON_DIRECTORY_MODE) shouldBe setOf(
                PosixPermission.OwnerRead,
                PosixPermission.OwnerWrite,
                PosixPermission.OwnerExecute,
                PosixPermission.GroupRead,
                PosixPermission.GroupExecute,
                PosixPermission.OthersRead,
                PosixPermission.OthersExecute,
            )
        }

        test("compare keys, stores, entries and events by value") {
            FileKey("1:2") shouldBe FileKey("1:2")
            FileKey("1:2").hashCode() shouldBe FileKey("1:2").hashCode()
            FileKey("1:2").toString() shouldBe "FileKey(1:2)"
            val path = FilePath.parse("a")
            listOf<(FilePath) -> WatchEvent>(
                { WatchEvent.Created(it) },
                { WatchEvent.Deleted(it) },
                { WatchEvent.Modified(it) },
                { WatchEvent.Overflow(it) },
            ).forEach { create ->
                create(path) shouldBe create(path)
                create(path).hashCode() shouldBe create(path).hashCode()
                create(path).toString() shouldContain "\"a\""
            }
        }
    }
})
