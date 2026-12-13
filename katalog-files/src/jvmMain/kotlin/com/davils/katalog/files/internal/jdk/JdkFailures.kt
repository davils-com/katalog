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
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import java.io.IOException
import java.nio.channels.ClosedChannelException
import java.nio.channels.NonReadableChannelException
import java.nio.channels.NonWritableChannelException
import java.nio.channels.OverlappingFileLockException
import java.nio.file.AccessDeniedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.ClosedDirectoryStreamException
import java.nio.file.ClosedWatchServiceException
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileSystemException
import java.nio.file.FileSystemLoopException
import java.nio.file.InvalidPathException
import java.nio.file.NoSuchFileException
import java.nio.file.NotDirectoryException
import java.nio.file.NotLinkException
import java.nio.file.attribute.UserPrincipalNotFoundException
import kotlin.reflect.KClass

internal object JdkFailures {
    private val types: List<Pair<KClass<out Exception>, FileError>> = listOf(
        NoSuchFileException::class to FileError.NotFound,
        UserPrincipalNotFoundException::class to FileError.NotFound,
        FileAlreadyExistsException::class to FileError.AlreadyExists,
        NotDirectoryException::class to FileError.NotDirectory,
        DirectoryNotEmptyException::class to FileError.NotEmpty,
        AccessDeniedException::class to FileError.AccessDenied,
        SecurityException::class to FileError.AccessDenied,
        NonReadableChannelException::class to FileError.AccessDenied,
        NonWritableChannelException::class to FileError.AccessDenied,
        NotLinkException::class to FileError.NotLink,
        FileSystemLoopException::class to FileError.LinkLoop,
        AtomicMoveNotSupportedException::class to FileError.CrossDevice,
        ClosedDirectoryStreamException::class to FileError.Closed,
        ClosedChannelException::class to FileError.Closed,
        ClosedWatchServiceException::class to FileError.Closed,
        OverlappingFileLockException::class to FileError.Locked,
        UnsupportedOperationException::class to FileError.Unsupported,
        InvalidPathException::class to FileError.InvalidPath,
        IllegalArgumentException::class to FileError.InvalidPath,
    )

    private val reasons: List<Pair<String, FileError>> = listOf(
        "No space left on device" to FileError.NoSpace,
        "Disk quota exceeded" to FileError.NoSpace,
        "Disc quota exceeded" to FileError.NoSpace,
        "Not a directory" to FileError.NotDirectory,
        "Is a directory" to FileError.IsDirectory,
        "Read-only file system" to FileError.ReadOnlyStore,
        "cross-device link" to FileError.CrossDevice,
        "Cross-device link" to FileError.CrossDevice,
        "File name too long" to FileError.NameTooLong,
        "Too many levels of symbolic links" to FileError.LinkLoop,
        "Device or resource busy" to FileError.Busy,
        "Resource busy" to FileError.Busy,
        "Text file busy" to FileError.Busy,
        "Operation not permitted" to FileError.AccessDenied,
        "Directory not empty" to FileError.NotEmpty,
    )

    private val linkFailures: Set<FileError> = setOf(
        FileError.AlreadyExists,
        FileError.NotFound,
        FileError.NotDirectory,
        FileError.CrossDevice,
        FileError.NoSpace,
        FileError.ReadOnlyStore,
        FileError.NameTooLong,
        FileError.LinkLoop,
        FileError.Busy,
    )

    fun linkFailureOf(exception: Exception): FileError {
        val error = of(exception)
        val isKept = error in linkFailures || exception is AccessDeniedException || exception is SecurityException
        return error.takeIf { isKept } ?: FileError.Unsupported
    }

    fun linked(action: () -> Unit): Raw<Unit> = try {
        action()
        done
    } catch (expected: IOException) {
        linkFailureOf(expected).failed()
    } catch (expected: SecurityException) {
        linkFailureOf(expected).failed()
    } catch (expected: UnsupportedOperationException) {
        linkFailureOf(expected).failed()
    }

    fun of(exception: Exception): FileError {
        val reason = (exception as? FileSystemException)?.reason
        val byReason = reason?.let { text -> reasons.firstOrNull { [fragment, _] -> fragment in text } }
        val byType = types.firstOrNull { [type, _] -> type.isInstance(exception) }
        return byReason?.second ?: byType?.second ?: FileError.Failed
    }

    inline fun <T> attempted(action: () -> T): Raw<T> = try {
        Raw.Ok(action())
    } catch (expected: IOException) {
        of(expected).failed()
    } catch (expected: SecurityException) {
        of(expected).failed()
    } catch (expected: IllegalStateException) {
        of(expected).failed()
    } catch (expected: UnsupportedOperationException) {
        of(expected).failed()
    } catch (expected: IllegalArgumentException) {
        of(expected).failed()
    }

    inline fun <T> attemptedRaw(action: () -> Raw<T>): Raw<T> = try {
        action()
    } catch (expected: IOException) {
        of(expected).failed()
    } catch (expected: SecurityException) {
        of(expected).failed()
    } catch (expected: IllegalStateException) {
        of(expected).failed()
    } catch (expected: UnsupportedOperationException) {
        of(expected).failed()
    } catch (expected: IllegalArgumentException) {
        of(expected).failed()
    }
}
