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

import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.StagingNames
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.using
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val TEMPORARY_SUFFIX: String = ".tmp"
private const val SAMPLE_TOKEN: String = "00000000000000000000000000000000"

/**
 * Returns the current directory of the process, the counterpart of `Path.of("").toAbsolutePath()`.
 *
 * @return the absolute path of the current directory.
 * @since 2.0.0
 */
public suspend fun LocalFiles.currentDirectory(): FilesResult<FilePath> {
    val current = FilePath.parse(text = "", style = style)
    return performed(path = null) { backend.absolute(current) }
}

/**
 * Returns [path] made absolute against the current directory, the counterpart of `Path.toAbsolutePath` and
 * `File.getAbsolutePath`; the disk is not read and `..` stays as it is.
 *
 * @param path the path.
 * @return the absolute path, or [FileError.InvalidPath] for a path of another style.
 * @since 2.0.0
 */
public suspend fun LocalFiles.absolutePath(path: FilePath): FilesResult<FilePath> = performed(path) { absoluteOf(path) }

/**
 * Returns the real path of the entry at [path], the counterpart of `Path.toRealPath` and `File.getCanonicalPath`:
 * absolute, every link followed, `.` and `..` resolved and, on Windows, the names written as the disk stores them.
 *
 * @param path the path of an existing entry.
 * @return the real path, or [FileError.NotFound].
 * @since 2.0.0
 */
public suspend fun LocalFiles.realPath(path: FilePath): FilesResult<FilePath> = performed(path) {
    absoluteOf(path).then { absolute -> backend.realPath(absolute) }
}

/**
 * Returns the temporary directory of the process: `TMPDIR` or `/tmp` on POSIX, the directory of `GetTempPath2W` on
 * Windows and `java.io.tmpdir` on the JVM.
 *
 * @return the absolute path of the temporary directory.
 * @since 2.0.0
 */
public suspend fun LocalFiles.temporaryDirectory(): FilesResult<FilePath> = performed(
    path = null,
) { backend.temporaryDirectory() }

/**
 * Returns the roots of the disk, the counterpart of `FileSystem.getRootDirectories` and `File.listRoots`: `/` on
 * POSIX, every drive on Windows.
 *
 * @return the roots.
 * @since 2.0.0
 */
public suspend fun LocalFiles.roots(): FilesResult<List<FilePath>> = performed(path = null) { backend.roots() }

/**
 * Returns the file store the entry at [path] lies on, the counterpart of `Files.getFileStore` and of the space queries
 * of `java.io.File`.
 *
 * @param path the path of an existing entry.
 * @return the store.
 * @since 2.0.0
 */
public suspend fun LocalFiles.store(path: FilePath): FilesResult<FileStore> = performed(path) {
    absoluteOf(path).then { absolute -> backend.store(absolute) }
}

/**
 * Creates a new empty file with an unpredictable name, the counterpart of `Files.createTempFile`.
 *
 * The name is [prefix], 32 hexadecimal digits of a random version 4 UUID of Kore and [suffix]; the file is created
 * without following a link and readable and writable only by its owner on POSIX. A name that exists already is
 * retried up to [FilesLimits.MAX_TEMPORARY_ATTEMPTS] times.
 *
 * @param directory the directory of the file, or `null` for [temporaryDirectory].
 * @param prefix the start of the name, at most [FilesLimits.MAX_TEMPORARY_AFFIX_LENGTH] characters.
 * @param suffix the end of the name, at most [FilesLimits.MAX_TEMPORARY_AFFIX_LENGTH] characters.
 * @return the path of the new file, or [FileError.InvalidPath] for a prefix or a suffix that is no part of a name.
 * @since 2.0.0
 */
public suspend fun LocalFiles.createTempFile(
    directory: FilePath? = null,
    prefix: String = "",
    suffix: String = TEMPORARY_SUFFIX,
): FilesResult<FilePath> = temporary(directory, prefix, suffix) { parent, name ->
    val opened = parent.openFile(name, OpenRequest.createNew(PosixPermission.OWNER_ONLY_FILE))
    opened.then { handle -> handle.using { done } }
}

/**
 * Creates a new empty directory with an unpredictable name, the counterpart of `Files.createTempDirectory`, under
 * the rules of [createTempFile]; it is accessible only by its owner on POSIX.
 *
 * @param directory the directory to create it in, or `null` for [temporaryDirectory].
 * @param prefix the start of the name.
 * @return the path of the new directory.
 * @since 2.0.0
 */
public suspend fun LocalFiles.createTempDirectory(
    directory: FilePath? = null,
    prefix: String = ""
): FilesResult<FilePath> = temporary(
    directory,
    prefix,
    suffix = "",
) { parent, name -> parent.createDirectory(name, PosixPermission.OWNER_ONLY_DIRECTORY) }

/**
 * Runs [block] with a new temporary directory and deletes the directory and everything in it afterwards, whether the
 * block returns, fails or is cancelled; the replacement of `File.deleteOnExit`, which needs global state.
 *
 * @param T the type of the result of the block.
 * @param prefix the start of the name of the directory.
 * @param block what runs with the directory.
 * @return the result of the block, or the failure of creating the directory; a failure of the deletion is returned
 * in place of a successful result.
 * @since 2.0.0
 */
public suspend fun <T> LocalFiles.withTemporaryDirectory(
    prefix: String = "",
    block: suspend (FilePath) -> T
): FilesResult<T> {
    val created = createTempDirectory(prefix = prefix)
    val directory = created.getOrNull() ?: return created as FilesResult.Failure
    val result = try {
        block(directory)
    } finally {
        withContext(NonCancellable) { deleteRecursively(directory) }
    }
    return FilesResult.Success(result)
}

private suspend fun LocalFiles.temporary(
    directory: FilePath?,
    prefix: String,
    suffix: String,
    create: (DirectoryHandle, String) -> Raw<Unit>,
): FilesResult<FilePath> {
    val base = directory?.let { found -> FilesResult.Success(found) } ?: temporaryDirectory()
    return when (base) {
        is FilesResult.Success -> createdIn(base = base.value, prefix = prefix, suffix = suffix, create = create)
        is FilesResult.Failure -> base
    }
}

private suspend fun LocalFiles.createdIn(
    base: FilePath,
    prefix: String,
    suffix: String,
    create: (DirectoryHandle, String) -> Raw<Unit>,
): FilesResult<FilePath> {
    val isShort =
        prefix.length <= FilesLimits.MAX_TEMPORARY_AFFIX_LENGTH &&
            suffix.length <= FilesLimits.MAX_TEMPORARY_AFFIX_LENGTH
    val isName = FilePath.problemOfName(prefix + SAMPLE_TOKEN + suffix, style) == null
    if (!isShort || !isName) return FilesResult.Failure(error = FileError.InvalidPath, path = base, systemCode = null)
    return performed(base) { attempted(base = base, prefix = prefix, suffix = suffix, create = create) }
}

private fun LocalFiles.attempted(
    base: FilePath,
    prefix: String,
    suffix: String,
    create: (DirectoryHandle, String) -> Raw<Unit>,
): Raw<FilePath> {
    var attempt = 0
    var outcome: Raw<FilePath> = FileError.AlreadyExists.failed()
    while (outcome.errorOrNull() == FileError.AlreadyExists && attempt < FilesLimits.MAX_TEMPORARY_ATTEMPTS) {
        attempt++
        val name = prefix + StagingNames.token() + suffix
        val path = base.resolve(name)
        outcome = locatedAbsolute(path) { parent, last -> create(parent, last) }.then { Raw.Ok(path) }
    }
    return outcome
}
