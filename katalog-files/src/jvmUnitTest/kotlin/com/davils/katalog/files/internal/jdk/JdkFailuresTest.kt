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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.errorOrNull
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileSystemException
import java.nio.file.NoSuchFileException

private const val FILE: String = "a"

private fun reasoned(reason: String?): FileSystemException = FileSystemException(FILE, null, reason)

class JdkFailuresTest : FunSpec({
    context("mapping the reason of the system") {
        test("names the error the reason states") {
            JdkFailures.of(reasoned("No space left on device")) shouldBe FileError.NoSpace
            JdkFailures.of(reasoned("Directory not empty")) shouldBe FileError.NotEmpty
            JdkFailures.of(reasoned("Invalid cross-device link")) shouldBe FileError.CrossDevice
        }

        test("falls back to a generic failure for an unknown reason") {
            JdkFailures.of(reasoned("Something else")) shouldBe FileError.Failed
            JdkFailures.of(reasoned(null)) shouldBe FileError.Failed
        }
    }

    context("mapping the type of the exception") {
        test("names the error of a known type") {
            JdkFailures.of(NoSuchFileException(FILE)) shouldBe FileError.NotFound
        }

        test("falls back to a generic failure for an unknown type") {
            JdkFailures.of(IllegalStateException(FILE)) shouldBe FileError.Failed
        }
    }

    context("mapping the failure of a hard link") {
        test("keeps what tells about the target and refuses what tells that links are not possible") {
            JdkFailures.linkFailureOf(FileAlreadyExistsException(FILE)) shouldBe FileError.AlreadyExists
            JdkFailures.linkFailureOf(NoSuchFileException(FILE)) shouldBe FileError.NotFound
            JdkFailures.linkFailureOf(AccessDeniedException(FILE)) shouldBe FileError.AccessDenied
            JdkFailures.linkFailureOf(SecurityException(FILE)) shouldBe FileError.AccessDenied
            JdkFailures.linkFailureOf(reasoned("Invalid cross-device link")) shouldBe FileError.CrossDevice
            JdkFailures.linkFailureOf(reasoned("Operation not permitted")) shouldBe FileError.Unsupported
            JdkFailures.linkFailureOf(reasoned("Too many links")) shouldBe FileError.Unsupported
            JdkFailures.linkFailureOf(UnsupportedOperationException(FILE)) shouldBe FileError.Unsupported
        }

        test("links once and turns every thrown failure into its error") {
            JdkFailures.linked { }.errorOrNull() shouldBe null
            JdkFailures.linked { throw FileAlreadyExistsException(FILE) }.errorOrNull() shouldBe FileError.AlreadyExists
            JdkFailures.linked { throw IOException(FILE) }.errorOrNull() shouldBe FileError.Unsupported
            JdkFailures.linked { throw SecurityException(FILE) }.errorOrNull() shouldBe FileError.AccessDenied
            JdkFailures.linked { throw UnsupportedOperationException(FILE) }.errorOrNull() shouldBe
                FileError.Unsupported
        }
    }
})
