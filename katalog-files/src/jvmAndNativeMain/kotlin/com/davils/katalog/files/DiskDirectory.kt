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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.ConfinedLocator
import com.davils.katalog.files.internal.disk.Lease
import com.davils.katalog.files.internal.disk.Spot
import com.davils.katalog.files.internal.disk.Trees
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.recover
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A directory of a [Disk], returned by [Disk.directory] or [DiskDirectory.directory]: the handle every operation on
 * the directory hangs off, without reading anything when it is created.
 *
 * Listings, walks, copies, deletions and mirrors are bounded by [DiskLimits] and never follow a symbolic link below the
 * directory unless a walk asks for it. The operations live here and in extension functions of [DiskDirectory] and
 * [Entry]:
 *
 * ```kotlin
 * val data = disk.directory("/srv/app/data")
 * data.ensureExists()
 * data.file("settings.json").write(json)
 * data.walk { include("*.log") }.collect { entry -> println(entry.path) }
 * ```
 *
 * A handle is immutable and safe to share between threads; two handles are equal when they name the same path of the
 * same disk the same way.
 *
 * @since 2.0.0
 */
public open class DiskDirectory internal constructor(spot: Spot) : Entry(spot) {
    /**
     * Returns the handle of the file at [relative] below this directory, such as `file("config/app.yaml")`.
     *
     * @param relative the path below this directory, in the style of the disk.
     * @return the handle.
     * @throws IllegalArgumentException if [relative] is no path of the style of the disk.
     * @since 2.0.0
     */
    public fun file(relative: String): DiskFile = DiskFile(spot.child(relative))

    /**
     * Returns the handle of the directory at [relative] below this directory.
     *
     * @param relative the path below this directory, in the style of the disk.
     * @return the handle.
     * @throws IllegalArgumentException if [relative] is no path of the style of the disk.
     * @since 2.0.0
     */
    public fun directory(relative: String): DiskDirectory = DiskDirectory(spot.child(relative))

    /**
     * Returns the handle of the entry of a type not known yet at [relative] below this directory.
     *
     * @param relative the path below this directory, in the style of the disk.
     * @return the handle.
     * @throws IllegalArgumentException if [relative] is no path of the style of the disk.
     * @since 2.0.0
     */
    public fun entry(relative: String): DiskEntry = DiskEntry(spot.child(relative))

    /**
     * Returns the handle of the symbolic link at [relative] below this directory.
     *
     * @param relative the path below this directory, in the style of the disk.
     * @return the handle.
     * @throws IllegalArgumentException if [relative] is no path of the style of the disk.
     * @since 2.0.0
     */
    public fun link(relative: String): DiskLink = DiskLink(spot.child(relative))

    /**
     * Returns the handle of the directory at [relative] below this directory: `disk.home / ".local" / "state"`.
     *
     * @param relative the path below this directory, in the style of the disk.
     * @return the handle.
     * @throws IllegalArgumentException if [relative] is no path of the style of the disk.
     * @since 2.0.0
     */
    public operator fun div(relative: String): DiskDirectory = directory(relative)

    /**
     * Copies the directory with everything in it to [target]: `copyTo(target) { overwrite(); keepAttributes() }`.
     *
     * Symbolic links are copied as links, never followed; a target directory that exists is merged with the copy.
     *
     * @param target the directory to copy to; it must not lie inside this directory.
     * @param options declares what happens to the entries that exist at the target, whether the attributes are kept
     * and whether missing parents are created.
     * @return [target].
     * @throws FileException if the directory is missing, the target lies inside it, with [FileError.InvalidPath], an
     * entry exists at the target without `overwrite()` or `onConflict { }`, a limit of [DiskLimits] is reached, or the
     * copy fails, all with [FileOperation.Copy]; what was copied before the failure stays.
     * @since 2.0.0
     */
    public suspend fun copyTo(target: DiskDirectory, options: CopyOptions.() -> Unit = {}): DiskDirectory {
        val declared = CopyOptions().apply(options)
        target.spot.run(FileOperation.Copy) {
            Trees.copied(source = spot, target = target.spot, options = declared, isFollowingRoot = isFollowingReads)
        }
        return target
    }

    /**
     * Moves the directory to [target] atomically, as [MoveOptions] describes: `moveTo(target) { allowCopy() }`.
     *
     * @param target where the directory goes.
     * @param options declares whether an existing empty target is replaced, whether a move across file stores may copy
     * and whether missing parents are created.
     * @return [target].
     * @throws FileException if the directory is missing, the target exists without `overwrite()` or is not empty, the
     * target lies on another file store without `allowCopy()`, the backend cannot move a directory without replacing,
     * with [FileError.Unsupported], or the move fails, with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun moveTo(target: DiskDirectory, options: MoveOptions.() -> Unit = {}): DiskDirectory {
        val declared = MoveOptions().apply(options)
        spot.run(FileOperation.Move) { Trees.moved(source = spot, target = target.spot, options = declared) }
        return target
    }

    /**
     * Renames the directory within its parent, atomically and without replacing an existing entry, as
     * [MoveOptions] describes for a move without `overwrite()`.
     *
     * @param name the new name, a single name without a separator.
     * @return the handle of the renamed directory.
     * @throws FileException if [name] is no valid name, with [FileError.InvalidPath], if an entry of that name exists,
     * with [FileError.AlreadyExists], if the file system cannot rename it without replacing, with
     * [FileError.Unsupported], or if the rename fails, all with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun renameTo(name: String): DiskDirectory = DiskDirectory(spot.renamedTo(name))

    /**
     * Flushes the directory itself to the storage device, the counterpart of `fsync` on an open directory: the entries
     * created, renamed or deleted in it survive a crash of the operating system once the call returns.
     *
     * A file store that cannot flush a directory, such as NTFS, which keeps its metadata in a journal of its own, is
     * left as it is. Inside [confined], the directory is flushed through the open handle of the block. A writer that
     * stages a file and renames it into place itself calls it after the rename, as [DiskFile.write] does.
     *
     * @throws FileException if the directory is missing, with [FileError.NotFound], is no directory, with
     * [FileError.NotDirectory], or the flush fails, all with [FileOperation.Write].
     * @since 2.0.0
     */
    public suspend fun sync() {
        spot.run(FileOperation.Write) {
            spot.directory { directory -> directory.sync().recover(FileError.Unsupported) { done } }
        }
    }

    /**
     * Runs [block] with this directory opened and confined, the counterpart of `SecureDirectoryStream`: every path
     * below the handle [block] receives is resolved relative to the open directory, so that renaming or swapping a
     * directory on the way for a link never redirects an operation.
     *
     * Inside, a path with `..`, an absolute path and a symbolic link on the way fail with
     * [FileError.ConfinementBreach] or [FileError.LinkLoop], and reads do not follow a link at the last name either.
     * The directory itself is opened without following a link at its last name. [Disk.capabilities] tells with
     * [FilesCapabilities.isAccessConfined] whether the backend resolves relative to the open directory at all, which
     * the JDK on Windows does not: it resolves every path inside the block as text. [FilesCapabilities.isConfined]
     * tells whether it creates entries relative to the open directory too. The handles of the block fail with
     * [FileError.Closed] once it returns.
     *
     * ```kotlin
     * uploads.confined { root ->
     *     root.file(name).write(bytes)
     * }
     * ```
     *
     * @param T the type of the result.
     * @param block works below the confined directory.
     * @return what [block] returns.
     * @throws FileException if the directory cannot be opened, with [FileOperation.Open]; [block] throws what it
     * throws.
     * @since 2.0.0
     */
    public suspend fun <T> confined(block: suspend (DiskDirectory) -> T): T {
        val handle = spot.run(FileOperation.Open) {
            spot.located { parent, name -> parent.openDirectory(name, isFollowingLinks = false) }
        }
        val locator = ConfinedLocator(Lease(handle) { opened -> opened.close() })
        val inside = FilePath.parse(text = "", style = path.style)
        val root = Spot(disk = disk, path = path, target = inside, locator = locator)
        return try {
            block(DiskDirectory(root))
        } finally {
            locator.close()
        }
    }

    override fun equals(other: Any?): Boolean = other is DiskDirectory && spot == other.spot

    override fun hashCode(): Int = spot.hashCode()

    override fun toString(): String = "DiskDirectory(${SafeText.quoted(path.toString())})"
}
