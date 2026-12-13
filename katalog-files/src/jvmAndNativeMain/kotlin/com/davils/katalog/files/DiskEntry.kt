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

import com.davils.katalog.files.internal.disk.Inspections
import com.davils.katalog.files.internal.disk.Spot
import com.davils.katalog.files.internal.disk.Trees
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.orNullIfMissing
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * An entry of a [Disk] whose type is not known yet, returned by [Disk.entry]; [resolve] finds the type.
 *
 * It asks about the entry itself, never following a symbolic link at its last name: a link is reported as a
 * [DiskLink]. A handle is immutable and safe to share between threads.
 *
 * @since 2.0.0
 */
public class DiskEntry internal constructor(internal val spot: Spot) {
    /**
     * The disk the entry belongs to.
     *
     * @since 2.0.0
     */
    public val disk: Disk get() = spot.disk

    /**
     * The path of the entry, as it was given.
     *
     * @since 2.0.0
     */
    public val path: FilePath get() = spot.path

    /**
     * Finds the type of the entry: a [DiskFile] for a regular file and for a device, a socket or a pipe, a
     * [DiskDirectory] or a [DiskLink].
     *
     * @return the typed entry, or `null` when nothing exists at the path.
     * @throws FileException if the entry cannot be read, with [FileOperation.Inspect].
     * @since 2.0.0
     */
    public suspend fun resolve(): Entry? = spot.run(FileOperation.Inspect) {
        val found = Inspections.attributes(spot, isFollowing = false).orNullIfMissing()
        found.map { attributes -> attributes?.let(spot::typed) }
    }

    /**
     * Tells whether an entry exists at the path, a broken link included.
     *
     * @return whether it exists.
     * @throws FileException if the directory on the way cannot be read, with [FileOperation.Inspect].
     * @since 2.0.0
     */
    public suspend fun exists(): Boolean =
        spot.run(FileOperation.Inspect) { Inspections.exists(spot, isFollowing = false) }

    /**
     * Reads what is known about the entry itself.
     *
     * @return the information.
     * @throws FileException if the entry is missing or cannot be read, with [FileOperation.Inspect].
     * @since 2.0.0
     */
    public suspend fun info(): FileInfo =
        FileInfo(spot.run(FileOperation.Inspect) { Inspections.attributes(spot, isFollowing = false) })

    /**
     * Reads what is known about the entry itself, or returns `null` when it is missing.
     *
     * @return the information, or `null`.
     * @throws FileException if the entry cannot be read for another reason, with [FileOperation.Inspect].
     * @since 2.0.0
     */
    public suspend fun infoOrNull(): FileInfo? {
        val found = spot.run(FileOperation.Inspect) {
            Inspections.attributes(spot, isFollowing = false).orNullIfMissing()
        }
        return found?.let(::FileInfo)
    }

    /**
     * Deletes the entry: a file, a link or an empty directory.
     *
     * @throws FileException if it is missing, with [FileError.NotFound], a directory that is not empty, with
     * [FileError.NotEmpty], or the deletion fails, all with [FileOperation.Delete].
     * @since 2.0.0
     */
    public suspend fun delete() {
        spot.run(FileOperation.Delete) { Inspections.deleted(spot) }
    }

    /**
     * Deletes the entry if it exists: a file, a link or an empty directory.
     *
     * @return whether an entry was deleted.
     * @throws FileException if the deletion fails, with [FileOperation.Delete].
     * @since 2.0.0
     */
    public suspend fun deleteIfExists(): Boolean = spot.run(FileOperation.Delete) { Inspections.deletedIfExists(spot) }

    /**
     * Deletes the entry with everything in it, never following a link.
     *
     * @return the number of entries deleted, `0` when nothing existed.
     * @throws FileException if a limit of [DiskLimits] is reached or a deletion fails, with [FileOperation.Delete].
     * @since 2.0.0
     */
    public suspend fun deleteRecursively(): Int = spot.run(FileOperation.Delete) { Trees.deleted(spot) }

    /**
     * Moves the entry, whatever its type, to [target] atomically, as [MoveOptions] describes.
     *
     * @param target where the entry goes.
     * @param options declares whether an existing target is replaced, whether a move across file stores may copy and
     * whether missing parents are created.
     * @return the handle of the entry at [target].
     * @throws FileException if the entry is missing, the target exists without `overwrite()`, the backend cannot move
     * it without replacing, with [FileError.Unsupported], or the move fails, with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun moveTo(target: DiskEntry, options: MoveOptions.() -> Unit = {}): DiskEntry {
        val declared = MoveOptions().apply(options)
        spot.run(FileOperation.Move) { Trees.moved(source = spot, target = target.spot, options = declared) }
        return target
    }

    /**
     * Renames the entry within its directory, atomically and without replacing an existing entry, as
     * [MoveOptions] describes for a move without `overwrite()`.
     *
     * @param name the new name, a single name without a separator.
     * @return the handle of the renamed entry.
     * @throws FileException if [name] is no valid name, with [FileError.InvalidPath], if an entry of that name exists,
     * with [FileError.AlreadyExists], if the file system cannot rename it without replacing, with
     * [FileError.Unsupported], or if the rename fails, all with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun renameTo(name: String): DiskEntry = DiskEntry(spot.renamedTo(name))

    /**
     * Returns the absolute path of the entry, resolving a relative path against the current directory, without
     * reading the disk otherwise.
     *
     * @return the absolute path.
     * @throws FileException if the current directory cannot be read, with [FileOperation.Locate].
     * @since 2.0.0
     */
    public suspend fun absolute(): FilePath = spot.run(FileOperation.Locate) { spot.absolute() }

    /**
     * Returns the real path of the entry: absolute, with every link on the way resolved.
     *
     * @return the real path.
     * @throws FileException if the entry is missing or cannot be resolved, with [FileOperation.Inspect].
     * @since 2.0.0
     */
    public suspend fun realPath(): FilePath = spot.run(FileOperation.Inspect) { Inspections.realPath(spot) }

    override fun equals(other: Any?): Boolean = other is DiskEntry && spot == other.spot

    override fun hashCode(): Int = spot.hashCode()

    override fun toString(): String = "DiskEntry(${SafeText.quoted(path.toString())})"
}
