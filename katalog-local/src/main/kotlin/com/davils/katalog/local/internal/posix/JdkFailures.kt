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
import com.davils.katalog.local.internal.host.failed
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
import kotlin.reflect.KClass

internal object JdkFailures {
    private val mappings: List<Pair<KClass<out Exception>, HostFailure>> = listOf(
        NoSuchFileException::class to HostFailure.NotFound,
        FileAlreadyExistsException::class to HostFailure.AlreadyExists,
        NotDirectoryException::class to HostFailure.NotDirectory,
        DirectoryNotEmptyException::class to HostFailure.NotEmpty,
        AccessDeniedException::class to HostFailure.AccessDenied,
        SecurityException::class to HostFailure.AccessDenied,
        NotLinkException::class to HostFailure.WrongKind,
        FileSystemLoopException::class to HostFailure.LinkLoop,
        ClosedDirectoryStreamException::class to HostFailure.Closed,
        ClosedChannelException::class to HostFailure.Closed,
        ClosedWatchServiceException::class to HostFailure.Closed,
        OverlappingFileLockException::class to HostFailure.Busy,
        UnsupportedOperationException::class to HostFailure.Unsupported,
        IllegalArgumentException::class to HostFailure.InvalidName,
    )

    private val noSpaceReasons: Set<String> = setOf(
        "No space left on device",
        "Disk quota exceeded",
        "Disc quota exceeded",
    )

    fun of(exception: Exception): HostFailure {
        if (isNoSpace(exception)) return HostFailure.NoSpace
        return mappings.firstOrNull { (type, _) -> type.isInstance(exception) }.failureOrIo()
    }

    private fun isNoSpace(exception: Exception): Boolean {
        val reason = (exception as? FileSystemException)?.reason ?: exception.message
        return exception is IOException && reason in noSpaceReasons
    }

    private fun Pair<KClass<out Exception>, HostFailure>?.failureOrIo(): HostFailure {
        if (this == null) return HostFailure.Io
        return second
    }

    inline fun <T> attempted(action: () -> T): HostResult<T> = try {
        HostResult.Ok(action())
    } catch (expected: IOException) {
        of(expected).failed()
    } catch (expected: SecurityException) {
        of(expected).failed()
    } catch (expected: ClosedDirectoryStreamException) {
        of(expected).failed()
    } catch (expected: ClosedWatchServiceException) {
        of(expected).failed()
    } catch (expected: OverlappingFileLockException) {
        of(expected).failed()
    } catch (expected: UnsupportedOperationException) {
        of(expected).failed()
    } catch (expected: IllegalArgumentException) {
        of(expected).failed()
    }
}
