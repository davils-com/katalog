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

import com.davils.katalog.files.internal.disk.Copier
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.using

/**
 * Opens the file at [path] as a [FileChannel], the counterpart of `FileChannel.open`.
 *
 * @param path the path of the file.
 * @param options how the file is opened; without [OpenOption.Write] or [OpenOption.Append] it is opened for reading.
 * [OpenOption.CreateNew] never follows a link in place of the file.
 * @param permissions the POSIX permissions of a file the call creates, or `null` for the default of the process;
 * ignored on Windows.
 * @return the open channel, which the caller closes.
 * @since 2.0.0
 */
public suspend fun LocalFiles.open(
    path: FilePath,
    options: Set<OpenOption> = setOf(OpenOption.Read),
    permissions: Set<PosixPermission>? = null,
): FilesResult<FileChannel> {
    val request = OpenRequest.of(options, permissions)
    val opened = performed(path) { located(path) { parent, name -> parent.openFile(name, request) } }
    return opened.map { handle ->
        FileChannel(
            path = path,
            files = this,
            handle = handle,
            isAppending = request.isAppending,
        )
    }
}

/**
 * Opens the directory at [path] as a [SecureDirectory], the counterpart of `Files.newDirectoryStream` returning a
 * `SecureDirectoryStream`.
 *
 * @param path the path of the directory; links on the way are followed, a link at the last name is not.
 * @return the open directory, which the caller closes.
 * @since 2.0.0
 */
public suspend fun LocalFiles.openSecureDirectory(path: FilePath): FilesResult<SecureDirectory> {
    val opened = performed(path) {
        absoluteOf(path).then { absolute -> openedDirectory(absolute) }
    }
    return opened.map { handle -> SecureDirectory(path = path, files = this, handle = handle) }
}

/**
 * Creates an empty file at [path], the counterpart of `Files.createFile` and `File.createNewFile`; a link in its
 * place is never followed.
 *
 * @param path the path of the new file.
 * @param permissions the POSIX permissions of the file, or `null` for the default of the process.
 * @return a success, or [FileError.AlreadyExists] when an entry is in its place.
 * @since 2.0.0
 */
public suspend fun LocalFiles.createFile(path: FilePath, permissions: Set<PosixPermission>? = null): FilesResult<Unit> {
    val request = OpenRequest.of(setOf(OpenOption.Write, OpenOption.CreateNew), permissions)
    return performed(path) {
        located(path) { parent, name -> parent.openFile(name, request).then { handle -> handle.using { done } } }
    }
}

/**
 * Creates the directory at [path], the counterpart of `Files.createDirectory` and `File.mkdir`; its parent must
 * exist.
 *
 * @param path the path of the new directory.
 * @param permissions the POSIX permissions of the directory, or `null` for the default of the process.
 * @return a success, or [FileError.AlreadyExists] when an entry is in its place.
 * @since 2.0.0
 */
public suspend fun LocalFiles.createDirectory(
    path: FilePath,
    permissions: Set<PosixPermission>? = null
): FilesResult<Unit> = performed(path) { located(path) { parent, name -> parent.createDirectory(name, permissions) } }

/**
 * Creates the directory at [path] and every missing parent, the counterpart of `Files.createDirectories` and
 * `File.mkdirs`; an existing directory is a success, an existing entry of another type is not.
 *
 * @param path the path of the directory.
 * @param permissions the POSIX permissions of every directory the call creates, or `null` for the default.
 * @return a success, or [FileError.NotDirectory] when an entry on the way is no directory.
 * @since 2.0.0
 */
public suspend fun LocalFiles.createDirectories(
    path: FilePath,
    permissions: Set<PosixPermission>? = null
): FilesResult<Unit> =
    performed(path) { absoluteOf(path).then { absolute -> createdDirectories(absolute, permissions) } }

/**
 * Creates a symbolic link at [link] that points to [target], the counterpart of `Files.createSymbolicLink`; the
 * target is stored as it is. Windows needs the developer mode or the right to create links.
 *
 * @param link the path of the new link.
 * @param target what the link points to, absolute or relative to the directory of the link.
 * @return a success, or [FileError.AlreadyExists] when an entry is in its place.
 * @since 2.0.0
 */
public suspend fun LocalFiles.createSymbolicLink(link: FilePath, target: FilePath): FilesResult<Unit> =
    performed(link) { located(link) { parent, name -> parent.createSymbolicLink(name, target.toString()) } }

/**
 * Creates a hard link at [link] to the existing file at [existing], the counterpart of `Files.createLink`.
 *
 * @param link the path of the new link.
 * @param existing the path of the file; a link at its last name is not followed.
 * @return a success, or [FileError.CrossDevice] when both lie on different file stores.
 * @since 2.0.0
 */
public suspend fun LocalFiles.createLink(link: FilePath, existing: FilePath): FilesResult<Unit> = performed(link) {
    located(existing) { source, sourceName ->
        located(link) { parent, name -> parent.createLink(name, source, sourceName) }
    }
}

/**
 * Returns what the symbolic link at [link] points to, the counterpart of `Files.readSymbolicLink`.
 *
 * @param link the path of the link.
 * @return the target as it is stored, or [FileError.NotLink] when the entry is no link.
 * @since 2.0.0
 */
public suspend fun LocalFiles.readSymbolicLink(link: FilePath): FilesResult<FilePath> = performed(link) {
    located(link) { parent, name -> parent.readSymbolicLink(name) }.then { text -> parsedTarget(text) }
}

/**
 * Deletes the entry at [path], the counterpart of `Files.delete` and `File.delete`: a file, a link or an empty
 * directory, never what a link points to.
 *
 * @param path the path of the entry.
 * @return a success, or [FileError.NotFound] or [FileError.NotEmpty].
 * @since 2.0.0
 */
public suspend fun LocalFiles.delete(path: FilePath): FilesResult<Unit> = performed(path) {
    located(path) { parent, name ->
        parent.attributes(name, isFollowingLinks = false).then { found -> parent.delete(name, found.isDirectory) }
    }
}

/**
 * Deletes the entry at [path] if it exists, the counterpart of `Files.deleteIfExists`.
 *
 * @param path the path of the entry.
 * @return whether an entry was deleted.
 * @since 2.0.0
 */
public suspend fun LocalFiles.deleteIfExists(path: FilePath): FilesResult<Boolean> = performed(path) {
    located(path) { parent, name ->
        val found = parent.attributes(name, isFollowingLinks = false)
        val deleted = found.then { attributes -> parent.delete(name, attributes.isDirectory) }
        deleted.map { true }.recover(FileError.NotFound) { Raw.Ok(false) }
    }
}

/**
 * Deletes the entry at [path] and, for a directory, everything below it, the counterpart of
 * `kotlin.io.path.deleteRecursively`.
 *
 * The tree is walked from open directories without following a link, so that a link inside it is deleted and never
 * what it points to, and swapping a directory for a link during the walk never redirects the deletion. The walk is
 * bounded by [LocalFilesConfiguration.maxWalkDepth] and [LocalFilesConfiguration.maxWalkEntries]; a tree beyond them
 * fails with [FileError.LimitExceeded] after what was deleted so far.
 *
 * @param path the path of the entry.
 * @return the number of entries deleted, `0` when nothing exists at [path].
 * @since 2.0.0
 */
public suspend fun LocalFiles.deleteRecursively(path: FilePath): FilesResult<Int> = performed(path) {
    located(path) { parent, name -> Copier.deletedTree(parent, name, configuration) }
}

/**
 * Copies the entry at [source] to [target], the counterpart of `Files.copy`: the content of a file, a directory
 * without its entries and, with [CopyOption.NoFollowLinks], a link as a link.
 *
 * @param source the path of the entry to copy.
 * @param target the path of the copy.
 * @param options how it is copied.
 * @return a success, or [FileError.AlreadyExists] when an entry is at [target] and [CopyOption.ReplaceExisting] is
 * not given.
 * @since 2.0.0
 */
public suspend fun LocalFiles.copy(
    source: FilePath,
    target: FilePath,
    options: Set<CopyOption> = emptySet()
): FilesResult<Unit> = performed(target) {
    located(source) { sourceParent, sourceName ->
        located(target) { targetParent, targetName ->
            Copier.copied(
                source = Copier.Entry(sourceParent, sourceName),
                target = Copier.Entry(targetParent, targetName),
                options = options,
            )
        }
    }
}

/**
 * Moves the entry at [source] to [target], the counterpart of `Files.move` and `File.renameTo`.
 *
 * A move within one file store is one rename of the operating system. A move to another store copies and deletes,
 * which is not atomic and moves a directory only when it is empty; [MoveOption.AtomicMove] refuses it with
 * [FileError.CrossDevice] instead.
 *
 * @param source the path of the entry to move.
 * @param target the new path of the entry.
 * @param options how it is moved.
 * @return a success, or [FileError.AlreadyExists] when an entry is at [target] and [MoveOption.ReplaceExisting] is
 * not given.
 * @since 2.0.0
 */
public suspend fun LocalFiles.move(
    source: FilePath,
    target: FilePath,
    options: Set<MoveOption> = emptySet()
): FilesResult<Unit> = performed(target) {
    located(source) { sourceParent, sourceName ->
        located(target) { targetParent, targetName ->
            Copier.moved(
                source = Copier.Entry(sourceParent, sourceName),
                target = Copier.Entry(targetParent, targetName),
                options = options,
            )
        }
    }
}

/**
 * Returns the paths of the entries in the directory at [path], sorted by name, the counterpart of `Files.list` and
 * `File.listFiles`.
 *
 * @param path the path of the directory; a link is followed.
 * @return the paths, [path] resolved with each name, or [FileError.LimitExceeded] when the directory holds more than
 * [LocalFilesConfiguration.maxListEntries] entries.
 * @since 2.0.0
 */
public suspend fun LocalFiles.list(path: FilePath): FilesResult<List<FilePath>> = performed(path) {
    directoryAt(path) { directory -> directory.names(configuration.maxListEntries) }
        .map { names -> names.sorted().map { name -> path.resolve(name) } }
}

private fun parsedTarget(text: String): Raw<FilePath> {
    val target = FilePath.parseOrNull(text) ?: return FileError.InvalidPath.failed()
    return Raw.Ok(target)
}

private fun LocalFiles.openedDirectory(absolute: FilePath): Raw<DirectoryHandle> {
    val name = absolute.name ?: return backend.openDirectory(absolute)
    val parent = absolute.parent ?: absolute
    val opened = backend.openDirectory(parent)
    return opened.then { directory -> directory.using { it.openDirectory(name, isFollowingLinks = false) } }
}

private fun LocalFiles.createdDirectories(absolute: FilePath, permissions: Set<PosixPermission>?): Raw<Unit> {
    val missing = ArrayList<FilePath>()
    var current: FilePath? = absolute
    while (current != null && !isDirectoryNow(current)) {
        missing.add(current)
        current = current.parent
    }
    return missing.asReversed().fold(done) { result, directory ->
        result.then { locatedAbsolute(directory) { parent, name -> createdOrExisting(parent, name, permissions) } }
    }
}

private fun LocalFiles.isDirectoryNow(path: FilePath): Boolean {
    val found = locatedAbsolute(path) { parent, name -> parent.attributes(name, isFollowingLinks = true) }
    val attributes = (found as? Raw.Ok)?.value
    return attributes?.isDirectory == true
}

private fun createdOrExisting(parent: DirectoryHandle, name: String, permissions: Set<PosixPermission>?,): Raw<Unit> =
    parent.createDirectory(name, permissions).recover(FileError.AlreadyExists) {
        parent.attributes(name, isFollowingLinks = true).then { found ->
            done.takeIf { found.isDirectory } ?: FileError.NotDirectory.failed()
        }
    }
