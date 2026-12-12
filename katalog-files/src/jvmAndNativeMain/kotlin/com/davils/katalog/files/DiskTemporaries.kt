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

import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Temporaries
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.using
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val TEMPORARY_SUFFIX: String = ".tmp"

/**
 * Creates a new directory with an unpredictable name in [parent], accessible only to its owner on POSIX, the
 * counterpart of `Files.createTempDirectory`: `disk.tempDirectory(prefix = "build-").use { directory -> }`.
 *
 * @param prefix the start of the name, at most [DiskLimits.MAX_TEMPORARY_AFFIX_LENGTH] characters.
 * @param parent where the directory is created; [Disk.temp] by default.
 * @return the directory, which [TempDirectory.close] deletes.
 * @throws FileException if [prefix] is no part of a name, with [FileError.InvalidPath], or the directory cannot be
 * created, all with [FileOperation.Create].
 * @since 2.0.0
 */
public suspend fun Disk.tempDirectory(prefix: String = "", parent: DiskDirectory = temp): TempDirectory {
    val base = parent.spot
    val created = base.run(FileOperation.Create) {
        Temporaries.created(base = base, prefix = prefix, suffix = "") { directory, name ->
            directory.createDirectory(name, PosixPermission.OWNER_ONLY_DIRECTORY)
        }
    }
    return TempDirectory(created)
}

/**
 * Creates a new empty file with an unpredictable name in [parent], accessible only to its owner on POSIX, the
 * counterpart of `Files.createTempFile`; the caller deletes it.
 *
 * @param prefix the start of the name, at most [DiskLimits.MAX_TEMPORARY_AFFIX_LENGTH] characters.
 * @param suffix the end of the name, at most [DiskLimits.MAX_TEMPORARY_AFFIX_LENGTH] characters.
 * @param parent where the file is created; [Disk.temp] by default.
 * @return the file.
 * @throws FileException if [prefix] or [suffix] is no part of a name, with [FileError.InvalidPath], or the file
 * cannot be created, all with [FileOperation.Create].
 * @since 2.0.0
 */
public suspend fun Disk.tempFile(
    prefix: String = "",
    suffix: String = TEMPORARY_SUFFIX,
    parent: DiskDirectory = temp,
): DiskFile {
    val base = parent.spot
    val created = base.run(FileOperation.Create) {
        Temporaries.created(base = base, prefix = prefix, suffix = suffix) { directory, name ->
            val opened = directory.openFile(name, OpenRequest.createNew(PosixPermission.OWNER_ONLY_FILE))
            opened.then { handle -> handle.using { done } }
        }
    }
    return DiskFile(created)
}

/**
 * Runs [block] with a new temporary directory and deletes it with everything in it afterwards, also when [block]
 * throws or is cancelled: `disk.withTempDirectory { directory -> }`.
 *
 * @param T the type of the result.
 * @param prefix the start of the name of the directory.
 * @param block works in the directory.
 * @return what [block] returns.
 * @throws FileException if the directory cannot be created, with [FileOperation.Create], or deleted, with
 * [FileOperation.Delete]; [block] throws what it throws.
 * @since 2.0.0
 */
public suspend fun <T> Disk.withTempDirectory(prefix: String = "", block: suspend (DiskDirectory) -> T): T {
    val directory = tempDirectory(prefix = prefix)
    return try {
        block(directory)
    } finally {
        withContext(NonCancellable) { directory.deleteRecursively() }
    }
}

/**
 * Runs [block] with a new empty temporary file and deletes it afterwards, also when [block] throws or is cancelled:
 * `disk.withTempFile(suffix = ".json") { file -> }`.
 *
 * @param T the type of the result.
 * @param prefix the start of the name of the file.
 * @param suffix the end of the name of the file.
 * @param block works with the file.
 * @return what [block] returns.
 * @throws FileException if the file cannot be created, with [FileOperation.Create], or deleted, with
 * [FileOperation.Delete]; [block] throws what it throws.
 * @since 2.0.0
 */
public suspend fun <T> Disk.withTempFile(
    prefix: String = "",
    suffix: String = TEMPORARY_SUFFIX,
    block: suspend (DiskFile) -> T,
): T {
    val file = tempFile(prefix = prefix, suffix = suffix)
    return try {
        block(file)
    } finally {
        withContext(NonCancellable) { file.deleteIfExists() }
    }
}
