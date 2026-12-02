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

package com.davils.katalog.local.internal.posix

import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.IOException
import java.nio.channels.ClosedChannelException
import java.nio.channels.OverlappingFileLockException
import java.nio.file.AccessDeniedException
import java.nio.file.ClosedDirectoryStreamException
import java.nio.file.ClosedWatchServiceException
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileSystemException
import java.nio.file.FileSystemLoopException
import java.nio.file.NoSuchFileException
import java.nio.file.NotDirectoryException
import java.nio.file.NotLinkException

private const val NAME: String = "name"

class JdkFailuresTest : FunSpec({
    context("an exception of the JDK") {
        test("maps to the failure it stands for") {
            val expected = mapOf(
                NoSuchFileException(NAME) to HostFailure.NotFound,
                FileAlreadyExistsException(NAME) to HostFailure.AlreadyExists,
                NotDirectoryException(NAME) to HostFailure.NotDirectory,
                DirectoryNotEmptyException(NAME) to HostFailure.NotEmpty,
                AccessDeniedException(NAME) to HostFailure.AccessDenied,
                SecurityException(NAME) to HostFailure.AccessDenied,
                NotLinkException(NAME) to HostFailure.WrongKind,
                FileSystemLoopException(NAME) to HostFailure.LinkLoop,
                ClosedDirectoryStreamException() to HostFailure.Closed,
                ClosedChannelException() to HostFailure.Closed,
                ClosedWatchServiceException() to HostFailure.Closed,
                OverlappingFileLockException() to HostFailure.Busy,
                UnsupportedOperationException(NAME) to HostFailure.Unsupported,
                IllegalArgumentException(NAME) to HostFailure.InvalidName,
                FileSystemException(NAME) to HostFailure.Io,
                IOException("No space left on device") to HostFailure.NoSpace,
                FileSystemException(NAME, null, "Disk quota exceeded") to HostFailure.NoSpace,
                FileSystemException(NAME, null, "Disc quota exceeded") to HostFailure.NoSpace,
                IllegalStateException("No space left on device") to HostFailure.Io,
                IOException(NAME) to HostFailure.Io,
                IllegalStateException(NAME) to HostFailure.Io,
            )

            expected.forEach { (exception, failure) -> JdkFailures.of(exception) shouldBe failure }
        }
    }

    context("an attempted action") {
        test("returns its value or the failure of what it threw") {
            JdkFailures.attempted { 1 } shouldBe HostResult.Ok(1)
            JdkFailures.attempted { throw NoSuchFileException(NAME) } shouldBe HostResult.Failed(HostFailure.NotFound)
            JdkFailures.attempted { throw SecurityException(NAME) } shouldBe HostResult.Failed(HostFailure.AccessDenied)
            JdkFailures.attempted { throw ClosedDirectoryStreamException() } shouldBe HostResult.Failed(
                HostFailure.Closed,
            )
            JdkFailures.attempted { throw ClosedWatchServiceException() } shouldBe HostResult.Failed(HostFailure.Closed)
            JdkFailures.attempted { throw OverlappingFileLockException() } shouldBe HostResult.Failed(HostFailure.Busy)
            JdkFailures.attempted { throw UnsupportedOperationException(NAME) } shouldBe HostResult.Failed(
                HostFailure.Unsupported,
            )
            JdkFailures.attempted { throw IllegalArgumentException(NAME) } shouldBe HostResult.Failed(
                HostFailure.InvalidName,
            )
        }
    }
})
