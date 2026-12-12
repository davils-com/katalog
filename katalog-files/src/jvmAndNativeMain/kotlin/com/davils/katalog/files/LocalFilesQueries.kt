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

import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.then

/**
 * Returns the attributes of the entry at [path], the counterpart of `Files.readAttributes`.
 *
 * @param path the path of the entry.
 * @param isFollowingLinks whether a symbolic link at the last name is followed; links on the way are always followed.
 * @return the attributes, or [FileError.NotFound].
 * @since 2.0.0
 */
public suspend fun LocalFiles.attributes(
    path: FilePath,
    isFollowingLinks: Boolean = true
): FilesResult<FileAttributes> =
    performed(path) { located(path) { parent, name -> parent.attributes(name, isFollowingLinks) } }

/**
 * Returns whether an entry exists at [path], the counterpart of `Files.exists`; a failure other than a missing entry,
 * such as a denied access, is reported, never taken for `false`.
 *
 * @param path the path of the entry.
 * @param isFollowingLinks whether a symbolic link at the last name is followed, so that a dangling link counts as
 * missing.
 * @return whether it exists.
 * @since 2.0.0
 */
public suspend fun LocalFiles.exists(path: FilePath, isFollowingLinks: Boolean = true): FilesResult<Boolean> =
    performed(path) {
        located(path) { parent, name -> existing(parent.attributes(name, isFollowingLinks)) }
    }

/**
 * Returns whether the entry at [path] is a regular file; a missing entry is none.
 *
 * @param path the path of the entry.
 * @param isFollowingLinks whether a symbolic link at the last name is followed.
 * @return whether it is a regular file.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isRegularFile(path: FilePath, isFollowingLinks: Boolean = true): FilesResult<Boolean> =
    typeIs(path, FileType.RegularFile, isFollowingLinks)

/**
 * Returns whether the entry at [path] is a directory; a missing entry is none.
 *
 * @param path the path of the entry.
 * @param isFollowingLinks whether a symbolic link at the last name is followed.
 * @return whether it is a directory.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isDirectory(path: FilePath, isFollowingLinks: Boolean = true): FilesResult<Boolean> =
    typeIs(path, FileType.Directory, isFollowingLinks)

/**
 * Returns whether the entry at [path] is a symbolic link; a missing entry is none.
 *
 * @param path the path of the entry.
 * @return whether it is a symbolic link.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isSymbolicLink(path: FilePath): FilesResult<Boolean> =
    typeIs(path, FileType.SymbolicLink, isFollowingLinks = false)

/**
 * Returns whether the entry at [path] is neither a regular file, a directory nor a link; a missing entry is none.
 *
 * @param path the path of the entry.
 * @param isFollowingLinks whether a symbolic link at the last name is followed.
 * @return whether it is another entry.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isOther(path: FilePath, isFollowingLinks: Boolean = true): FilesResult<Boolean> =
    typeIs(path, FileType.Other, isFollowingLinks)

/**
 * Returns whether the running program may read the entry at [path], as the operating system decides with its
 * permissions and access lists; the counterpart of `Files.isReadable` and `File.canRead`.
 *
 * @param path the path of the entry.
 * @return whether it is readable; `false` for a missing entry.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isReadable(path: FilePath): FilesResult<Boolean> = accessible(path, AccessMode.Read)

/**
 * Returns whether the running program may write the entry at [path]; the counterpart of `Files.isWritable` and
 * `File.canWrite`.
 *
 * @param path the path of the entry.
 * @return whether it is writable; `false` for a missing entry.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isWritable(path: FilePath): FilesResult<Boolean> = accessible(path, AccessMode.Write)

/**
 * Returns whether the running program may run the file or enter the directory at [path]; the counterpart of
 * `Files.isExecutable` and `File.canExecute`.
 *
 * @param path the path of the entry.
 * @return whether it is executable; `false` for a missing entry.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isExecutable(path: FilePath): FilesResult<Boolean> = accessible(path, AccessMode.Execute)

/**
 * Returns whether the entry at [path] is hidden, the counterpart of `Files.isHidden`: on POSIX when its name starts
 * with a dot, on Windows when it carries [DosAttribute.Hidden].
 *
 * @param path the path of the entry.
 * @return whether it is hidden.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isHidden(path: FilePath): FilesResult<Boolean> {
    val name = path.name.orEmpty()
    if (style == PathStyle.Posix) return FilesResult.Success(name.startsWith(HIDDEN_PREFIX))
    return attributes(
        path,
        isFollowingLinks = false,
    ).map { found -> found.dosAttributes?.contains(DosAttribute.Hidden) == true }
}

/**
 * Returns whether [first] and [second] name the same file, the counterpart of `Files.isSameFile`: equal paths are the
 * same without a look at the disk, other paths when the [FileKey]s of the files they lead to are equal.
 *
 * @param first one path.
 * @param second the other path.
 * @return whether both name the same file.
 * @since 2.0.0
 */
public suspend fun LocalFiles.isSameFile(first: FilePath, second: FilePath): FilesResult<Boolean> {
    if (first == second) return FilesResult.Success(true)
    return performed(first) {
        located(first) { parent, name -> parent.attributes(name, isFollowingLinks = true) }.then { found ->
            located(second) { parent, name -> parent.attributes(name, isFollowingLinks = true) }
                .map { other -> found.key != null && found.key == other.key }
        }
    }
}

/**
 * Returns the length of the file at [path] in bytes, the counterpart of `Files.size` and `File.length`.
 *
 * @param path the path of the file; a link is followed.
 * @return the length.
 * @since 2.0.0
 */
public suspend fun LocalFiles.size(path: FilePath): FilesResult<Long> = attributes(path).map { found -> found.size }

private const val HIDDEN_PREFIX: String = "."

private fun existing(attributes: Raw<FileAttributes>): Raw<Boolean> =
    attributes.map { true }.recover(FileError.NotFound) { Raw.Ok(false) }

private suspend fun LocalFiles.typeIs(path: FilePath, type: FileType, isFollowingLinks: Boolean): FilesResult<Boolean> =
    performed(path) {
        located(path) { parent, name ->
            val found = parent.attributes(name, isFollowingLinks).map { attributes -> attributes.type == type }
            found.recover(FileError.NotFound) { Raw.Ok(false) }
        }
    }

private suspend fun LocalFiles.accessible(path: FilePath, mode: AccessMode): FilesResult<Boolean> = performed(path) {
    located(path) { parent, name -> parent.access(name, mode).recover(FileError.NotFound) { Raw.Ok(false) } }
}
