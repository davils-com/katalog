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

import com.davils.katalog.files.internal.disk.Confined
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.Lease
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.toResult
import kotlinx.coroutines.withContext
import kotlin.time.Instant

/**
 * An open directory that every operation resolves its paths against, the counterpart of
 * `java.nio.file.SecureDirectoryStream`, opened by [LocalFiles.openSecureDirectory].
 *
 * Every path given to it is relative and is walked name by name from the open directory without following a symbolic
 * link, neither on the way nor at its last name: a link is reported by [attributes] as [FileType.SymbolicLink] and
 * refused everywhere else with [FileError.LinkLoop]. A path that is absolute or contains `..` is refused with
 * [FileError.ConfinementBreach] before anything is read. Swapping a directory on the way for a link therefore never
 * redirects an operation outside the directory. Where [FilesCapabilities.isConfined] is `false`, creating directories
 * and links and reading links go through the path of the directory instead and lose that guarantee for those
 * operations only.
 *
 * The directory must be closed by its user; closing it waits for the operations that run on it at that moment, and
 * closing it twice does nothing. It is safe to share between coroutines and threads.
 *
 * @property path the path the directory was opened at.
 * @since 2.0.0
 */
public class SecureDirectory internal constructor(
    public val path: FilePath,
    private val files: LocalFiles,
    handle: DirectoryHandle,
) : AutoCloseable {
    private val lease = Lease(handle) { opened -> opened.close() }

    /**
     * Whether the directory is still open.
     *
     * @since 2.0.0
     */
    public val isOpen: Boolean get() = lease.isOpen

    /**
     * Returns the attributes of the entry at [relative] without following a link; the empty path names the directory
     * itself.
     *
     * @param relative the path of the entry, relative to this directory.
     * @return the attributes.
     * @since 2.0.0
     */
    public suspend fun attributes(relative: FilePath): FilesResult<FileAttributes> =
        located(relative) { parent, name -> parent.attributes(name, isFollowingLinks = false) }

    /**
     * Returns whether an entry exists at [relative], a link counting as the entry it is.
     *
     * @param relative the path of the entry.
     * @return whether it exists.
     * @since 2.0.0
     */
    public suspend fun exists(relative: FilePath): FilesResult<Boolean> = located(relative) { parent, name ->
        val found = parent.attributes(name, isFollowingLinks = false).map { true }
        found.recover(FileError.NotFound) { Raw.Ok(false) }
    }

    /**
     * Returns the names in the directory at [relative], sorted, without `.` and `..`, at most
     * [LocalFilesConfiguration.maxListEntries] of them.
     *
     * @param relative the path of the directory; the empty path lists this directory.
     * @return the names, or [FileError.LimitExceeded] when there are more.
     * @since 2.0.0
     */
    public suspend fun list(
        relative: FilePath = FilePath.parse(
            text = "",
            style = path.style,
        )
    ): FilesResult<List<String>> =
        directory(relative) { directory -> directory.names(files.configuration.maxListEntries).map { it.sorted() } }

    /**
     * Opens the directory at [relative] as another [SecureDirectory], which outlives this one.
     *
     * @param relative the path of the directory.
     * @return the open directory.
     * @since 2.0.0
     */
    public suspend fun openDirectory(relative: FilePath): FilesResult<SecureDirectory> {
        val opened = leased { root ->
            Confined.namesOf(relative).then { names -> openedAt(root, names) }
        }
        return opened.map { handle -> SecureDirectory(path = path.resolve(relative), files = files, handle = handle) }
    }

    /**
     * Opens the file at [relative] as a [FileChannel], never following a link.
     *
     * @param relative the path of the file.
     * @param options how the file is opened; without [OpenOption.Write] or [OpenOption.Append] it is opened for
     * reading.
     * @param permissions the POSIX permissions of a file the call creates, or `null` for the default of the process;
     * ignored on Windows.
     * @return the open channel.
     * @since 2.0.0
     */
    public suspend fun open(
        relative: FilePath,
        options: Set<OpenOption> = setOf(OpenOption.Read),
        permissions: Set<PosixPermission>? = null,
    ): FilesResult<FileChannel> {
        val request = OpenRequest.of(options + OpenOption.NoFollowLinks, permissions)
        val opened = located(relative) { parent, name -> parent.openFile(name, request) }
        return opened.map { handle ->
            FileChannel(
                path = path.resolve(relative),
                files = files,
                handle = handle,
                isAppending = request.isAppending,
            )
        }
    }

    /**
     * Creates the directory at [relative]; its parent must exist.
     *
     * @param relative the path of the new directory.
     * @param permissions the POSIX permissions of the directory, or `null` for the default of the process.
     * @return a success, or [FileError.AlreadyExists] when an entry is in its place.
     * @since 2.0.0
     */
    public suspend fun createDirectory(
        relative: FilePath,
        permissions: Set<PosixPermission>? = null
    ): FilesResult<Unit> = located(relative) { parent, name -> parent.createDirectory(name, permissions) }

    /**
     * Creates a symbolic link at [relative] that points to [target]; the target is stored as it is and may point
     * anywhere, because this directory never follows it.
     *
     * @param relative the path of the new link.
     * @param target what the link points to.
     * @return a success or the failure.
     * @since 2.0.0
     */
    public suspend fun createSymbolicLink(relative: FilePath, target: FilePath): FilesResult<Unit> =
        located(relative) { parent, name -> parent.createSymbolicLink(name, target.toString()) }

    /**
     * Returns what the symbolic link at [relative] points to.
     *
     * @param relative the path of the link.
     * @return the target, or [FileError.NotLink] when the entry is no link.
     * @since 2.0.0
     */
    public suspend fun readSymbolicLink(relative: FilePath): FilesResult<FilePath> = located(relative) { parent, name ->
        parent.readSymbolicLink(name).then { text -> targetOf(text) }
    }

    /**
     * Deletes the entry at [relative]: a file, a link or an empty directory, never what a link points to.
     *
     * @param relative the path of the entry.
     * @return a success, or [FileError.NotFound] or [FileError.NotEmpty].
     * @since 2.0.0
     */
    public suspend fun delete(relative: FilePath): FilesResult<Unit> = located(relative) { parent, name ->
        parent.attributes(name, isFollowingLinks = false).then { found -> parent.delete(name, found.isDirectory) }
    }

    /**
     * Moves the entry at [relative] to [targetRelative] in [target], with one rename of the operating system.
     *
     * @param relative the path of the entry.
     * @param target the directory the entry moves into; it may be this one.
     * @param targetRelative the path of the entry in [target].
     * @param isReplacing whether an entry at the target is replaced.
     * @return a success, or [FileError.AlreadyExists] or [FileError.CrossDevice].
     * @since 2.0.0
     */
    public suspend fun move(
        relative: FilePath,
        target: SecureDirectory,
        targetRelative: FilePath,
        isReplacing: Boolean = false,
    ): FilesResult<Unit> = located(relative) { parent, name ->
        target.lease.leased { targetRoot ->
            Confined.located(targetRoot, targetRelative) { targetParent, targetName ->
                parent.rename(name = name, target = targetParent, targetName = targetName, isReplacing = isReplacing)
            }
        }
    }

    /**
     * Sets the POSIX permissions of the entry at [relative], never of what a link points to.
     *
     * @param relative the path of the entry.
     * @param permissions the new permissions.
     * @return a success, or [FileError.Unsupported] on Windows.
     * @since 2.0.0
     */
    public suspend fun setPermissions(relative: FilePath, permissions: Set<PosixPermission>): FilesResult<Unit> =
        located(relative) { parent, name -> parent.setPermissions(name, permissions, isFollowingLinks = false) }

    /**
     * Sets the times of the entry at [relative]; a `null` time stays as it is.
     *
     * @param relative the path of the entry.
     * @param lastModified the new time of the last change.
     * @param lastAccess the new time of the last read.
     * @return a success or the failure.
     * @since 2.0.0
     */
    public suspend fun setTimes(
        relative: FilePath,
        lastModified: Instant?,
        lastAccess: Instant? = null
    ): FilesResult<Unit> {
        val change = TimesChange(lastModified = lastModified, lastAccess = lastAccess, creation = null)
        return located(relative) { parent, name -> parent.setTimes(name, change, isFollowingLinks = false) }
    }

    /**
     * Writes the entries of the directory through to the disk, so that a rename or a creation in it survives a crash.
     *
     * @return a success, or [FileError.Unsupported] where the system cannot flush a directory, as on Windows.
     * @since 2.0.0
     */
    public suspend fun sync(): FilesResult<Unit> = performed { lease.leased { root -> root.sync() } }

    /**
     * Closes the directory; closing it again does nothing.
     *
     * @since 2.0.0
     */
    override fun close() {
        lease.close()
    }

    private fun openedAt(root: DirectoryHandle, names: List<String>): Raw<DirectoryHandle> {
        val last = names.lastOrNull() ?: return FileError.InvalidPath.failed()
        return Confined.descended(
            root,
            names.dropLast(1),
        ) { parent -> parent.openDirectory(last, isFollowingLinks = false) }
    }

    private fun targetOf(text: String): Raw<FilePath> {
        val target = FilePath.parseOrNull(text, style = path.style) ?: return FileError.InvalidPath.failed()
        return Raw.Ok(target)
    }

    private suspend fun <T> located(relative: FilePath, action: (DirectoryHandle, String) -> Raw<T>): FilesResult<T> =
        performed { lease.leased { root -> Confined.located(root, relative, action) } }

    private suspend fun <T> directory(relative: FilePath, action: (DirectoryHandle) -> Raw<T>): FilesResult<T> =
        performed { lease.leased { root -> Confined.directoryAt(root, relative, action) } }

    private suspend fun <T> leased(action: (DirectoryHandle) -> Raw<T>): FilesResult<T> =
        performed { lease.leased(action) }

    private suspend fun <T> performed(block: () -> Raw<T>): FilesResult<T> =
        withContext(files.configuration.context) { block() }.toResult(path)

    override fun toString(): String = "SecureDirectory(isOpen=$isOpen)"
}
