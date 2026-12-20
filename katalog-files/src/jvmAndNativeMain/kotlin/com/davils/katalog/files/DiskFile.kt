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

import com.davils.katalog.files.internal.disk.Spot
import com.davils.katalog.files.internal.disk.Trees
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A file of a [Disk], returned by [Disk.file] or [DiskDirectory.file]: the handle every operation on the file hangs
 * off, without reading anything when it is created.
 *
 * Reading follows a symbolic link at the last name of the path, except inside [DiskDirectory.confined]; changing never
 * does. Reads are bounded by [DiskLimits.maxReadSize], writes are atomic and durable unless `fast()` says otherwise.
 * The operations live here and in extension functions of [DiskFile] and [Entry]:
 *
 * ```kotlin
 * val file = disk.file("/etc/app/config.yaml")
 * val text = file.readTextOrNull() ?: "defaults: true"
 * file.write(text) { createParents() }
 * ```
 *
 * A handle is immutable and safe to share between threads; two handles are equal when they name the same path of the
 * same disk the same way.
 *
 * @since 2.0.0
 */
public class DiskFile internal constructor(spot: Spot) : Entry(spot) {
    /**
     * Copies the file to [target], staged next to it and renamed into place, so that a reader never sees part of the
     * copy: `copyTo(target) { overwrite(); keepAttributes() }`.
     *
     * @param target the file to create; it may belong to another disk or confined directory.
     * @param options declares what happens to an existing target, whether the attributes are kept and whether
     * missing parents are created.
     * @return [target].
     * @throws FileException if the file is missing, the target exists without `overwrite()`, or the copy fails, with
     * [FileOperation.Copy].
     * @since 2.0.0
     */
    public suspend fun copyTo(target: DiskFile, options: CopyOptions.() -> Unit = {}): DiskFile {
        val declared = CopyOptions().apply(options)
        target.spot.run(FileOperation.Copy) {
            Trees.copied(source = spot, target = target.spot, options = declared, isFollowingRoot = isFollowingReads)
        }
        return target
    }

    /**
     * Moves the file to [target] atomically, as [MoveOptions] describes: `moveTo(target) { overwrite() }`.
     *
     * @param target where the file goes.
     * @param options declares whether an existing target is replaced, whether a move across file stores may copy
     * and whether missing parents are created.
     * @return [target].
     * @throws FileException if the file is missing, the target exists without `overwrite()`, the target lies on another
     * file store without `allowCopy()`, the file system cannot move it without replacing, with
     * [FileError.Unsupported], or the move fails, with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun moveTo(target: DiskFile, options: MoveOptions.() -> Unit = {}): DiskFile {
        val declared = MoveOptions().apply(options)
        spot.run(FileOperation.Move) { Trees.moved(source = spot, target = target.spot, options = declared) }
        return target
    }

    /**
     * Renames the file within its directory, atomically and without replacing an existing entry, as
     * [MoveOptions] describes for a move without `overwrite()`.
     *
     * @param name the new name, a single name without a separator.
     * @return the handle of the renamed file.
     * @throws FileException if [name] is no valid name, with [FileError.InvalidPath], if an entry of that name exists,
     * with [FileError.AlreadyExists], if the file system cannot rename it without replacing, with
     * [FileError.Unsupported], or if the rename fails, all with [FileOperation.Move].
     * @since 2.0.0
     */
    public suspend fun renameTo(name: String): DiskFile = DiskFile(spot.renamedTo(name))

    /**
     * Creates [target] as another name of this file, a hard link, the counterpart of `Files.createLink`.
     *
     * @param target the new name, on the same file store.
     * @return [target].
     * @throws FileException if the file is missing, the target exists, the stores differ or the file store refuses
     * hard links, with [FileOperation.Link].
     * @since 2.0.0
     */
    public suspend fun hardLinkTo(target: DiskFile): DiskFile {
        target.spot.run(FileOperation.Link) {
            spot.located { source, sourceName ->
                target.spot.located { parent, name -> parent.createLink(name, source, sourceName) }
            }
        }
        return target
    }

    /**
     * Opens a channel on the file: `open { read(); write() }.use { channel -> channel.read(at = 0, into = buffer) }`.
     *
     * A channel for writing or appending, and every channel inside [DiskDirectory.confined], never follows a
     * symbolic link at the last name.
     *
     * @param options declares how the file is opened; for reading without a declaration.
     * @return the channel, which the caller closes.
     * @throws FileException if the file cannot be opened, with [FileOperation.Open].
     * @since 2.0.0
     */
    public suspend fun open(options: OpenOptions.() -> Unit = {}): FileChannel {
        val declared = OpenOptions().apply(options)
        val request = declared.request(spot.isFollowingReads)
        val handle = spot.run(FileOperation.Open) {
            when (request.isWriting) {
                true -> spot.located { parent, name -> parent.openFile(name, request) }
                false -> spot.inspected { parent, name -> parent.openFile(name, request) }
            }
        }
        return FileChannel(spot = spot, handle = handle, isAppending = request.isAppending)
    }

    override fun equals(other: Any?): Boolean = other is DiskFile && spot == other.spot

    override fun hashCode(): Int = spot.hashCode()

    override fun toString(): String = "DiskFile(${SafeText.quoted(path.toString())})"
}
