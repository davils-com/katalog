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

import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.Spot
import com.davils.katalog.files.internal.disk.StagingNames
import com.davils.katalog.files.internal.disk.Trees
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A symbolic link of a [Disk], returned by [Disk.link] or [DiskDirectory.link]: the link itself, never what it points
 * to.
 *
 * ```kotlin
 * disk.link("/srv/app/current").create(target = path("releases/2026-12-12"), overwrite = true)
 * disk.link("/srv/app/current").target()
 * ```
 *
 * The operations every entry offers, such as `exists()` or `delete()`, are extension functions of [Entry] and work on
 * the link, not on its target. A handle is immutable and safe to share between threads.
 *
 * @since 2.0.0
 */
public class DiskLink internal constructor(spot: Spot) : Entry(spot) {
    override val isFollowingReads: Boolean get() = false

    /**
     * Creates the link, pointing to [target], the counterpart of `Files.createSymbolicLink`.
     *
     * The target is stored as it is given: a relative target is resolved against the directory of the link when the
     * link is followed. With [overwrite] the link is created under a staging name and renamed over an existing file or
     * link at once, so that the path never disappears.
     *
     * @param target what the link points to; it need not exist.
     * @param overwrite whether an existing file or link at the path is replaced.
     * @return this link.
     * @throws FileException if an entry exists without [overwrite], with [FileError.AlreadyExists], if the platform
     * refuses symbolic links, with [FileError.Unsupported] or [FileError.AccessDenied], or if the creation fails, all
     * with [FileOperation.Link].
     * @since 2.0.0
     */
    public suspend fun create(target: FilePath, overwrite: Boolean = false): DiskLink {
        val text = target.toString()
        spot.run(FileOperation.Link) {
            spot.located { parent, name ->
                when (overwrite) {
                    true -> replaced(parent = parent, name = name, text = text)
                    false -> parent.createSymbolicLink(name, text)
                }
            }
        }
        return this
    }

    /**
     * Reads what the link points to, as it is stored, the counterpart of `Files.readSymbolicLink`.
     *
     * @return the target, relative or absolute.
     * @throws FileException if the link is missing, the entry is no link, with [FileError.NotLink], or the stored
     * target is no path of the style of the disk, with [FileError.InvalidPath], all with [FileOperation.Link].
     * @since 2.0.0
     */
    public suspend fun target(): FilePath = spot.run(FileOperation.Link) {
        spot.inspected { parent, name -> parent.readSymbolicLink(name) }.then { text ->
            val parsed = FilePath.parseOrNull(text, path.style)
            parsed?.let { found -> Raw.Ok(found) } ?: FileError.InvalidPath.failed()
        }
    }

    /**
     * Copies the link itself to [target], pointing to the same target: `copyTo(target) { overwrite() }`.
     *
     * @param target the link to create.
     * @param options declares what happens to an existing target and whether missing parents are created.
     * @return [target].
     * @throws FileException if the link is missing, the target exists without `overwrite()`, or the copy fails, with
     * [FileOperation.Copy].
     * @since 2.0.0
     */
    public suspend fun copyTo(target: DiskLink, options: CopyOptions.() -> Unit = {}): DiskLink {
        val declared = CopyOptions().apply(options)
        target.spot.run(FileOperation.Copy) {
            Trees.copied(source = spot, target = target.spot, options = declared, isFollowingRoot = false)
        }
        return target
    }

    /**
     * Moves the link itself to [target] atomically, as [MoveOptions] describes.
     *
     * @param target where the link goes.
     * @param options declares whether an existing target is replaced, whether a move across file stores may copy and
     * whether missing parents are created.
     * @return [target].
     * @throws FileException if the link is missing, the target exists without `overwrite()`, the backend cannot move a
     * link without replacing, with [FileError.Unsupported], or the move fails, with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun moveTo(target: DiskLink, options: MoveOptions.() -> Unit = {}): DiskLink {
        val declared = MoveOptions().apply(options)
        spot.run(FileOperation.Move) { Trees.moved(source = spot, target = target.spot, options = declared) }
        return target
    }

    /**
     * Renames the link within its directory, atomically and without replacing an existing entry, as
     * [MoveOptions] describes for a move without `overwrite()`.
     *
     * @param name the new name, a single name without a separator.
     * @return the handle of the renamed link.
     * @throws FileException if [name] is no valid name, with [FileError.InvalidPath], if an entry of that name exists,
     * with [FileError.AlreadyExists], if the file system cannot rename it without replacing, with
     * [FileError.Unsupported], or if the rename fails, all with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun renameTo(name: String): DiskLink = DiskLink(spot.renamedTo(name))

    private fun replaced(parent: DirectoryHandle, name: String, text: String): Raw<Unit> {
        val staging = StagingNames.next()
        val created = parent.createSymbolicLink(name = staging, target = text)
        val renamed = created.then {
            parent.rename(name = staging, target = parent, targetName = name, isReplacing = true)
        }
        if (renamed is Raw.Failed && created is Raw.Ok) parent.delete(staging, isDirectory = false)
        return renamed
    }

    override fun equals(other: Any?): Boolean = other is DiskLink && spot == other.spot

    override fun hashCode(): Int = spot.hashCode()

    override fun toString(): String = "DiskLink(${SafeText.quoted(path.toString())})"
}
