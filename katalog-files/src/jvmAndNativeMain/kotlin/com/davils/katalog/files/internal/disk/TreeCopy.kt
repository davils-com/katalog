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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.Conflict
import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.Leaves.Copied

internal class TreeCopy(
    private val limits: DiskLimits,
    private val isKeeping: Boolean,
    private val conflictOf: (FilePath, FileAttributes) -> Conflict,
) {
    private val frames = ArrayList<Frame>()
    private var count: Int = 0

    fun copied(source: Copied, target: Copied, root: FilePath): Raw<Int> {
        var outcome = entryCopied(source = source, target = target, relative = root)
        try {
            while (outcome is Raw.Ok && frames.isNotEmpty()) outcome = step()
        } finally {
            frames.forEach { frame -> frame.close() }
            frames.clear()
        }
        return outcome.map { count }
    }

    private fun step(): Raw<Unit> {
        val frame = frames.last()
        if (!frame.names.hasNext()) return finished(frame)
        val name = frame.names.next()
        return entryCopied(
            source = Copied(parent = frame.source, name = name),
            target = Copied(parent = frame.target, name = name),
            relative = frame.relative.resolve(name),
        )
    }

    private fun finished(frame: Frame): Raw<Unit> {
        frames.removeAt(frames.lastIndex)
        frame.close()
        return Leaves.timesKept(target = frame.origin, attributes = frame.attributes, isKeeping = isKeeping)
    }

    private fun entryCopied(source: Copied, target: Copied, relative: FilePath): Raw<Unit> {
        if (count >= limits.maxWalkEntries) return FileError.LimitExceeded.failed()
        count++
        return source.parent.attributes(source.name, source.isFollowing).then { attributes ->
            val existing = target.parent.attributes(target.name, isFollowingLinks = false).orNullIfMissing()
            existing.then { found ->
                val placed = Placed(source = source, target = target, relative = relative, attributes = attributes)
                found?.let { present -> conflicted(placed, present) } ?: created(placed)
            }
        }
    }

    private fun conflicted(placed: Placed, found: FileAttributes): Raw<Unit> {
        val isMerge = placed.attributes.isDirectory && found.isDirectory
        if (isMerge) {
            return entered(
                source = placed.source,
                target = placed.target,
                relative = placed.relative,
                attributes = placed.attributes,
            )
        }
        return when (conflictOf(placed.relative, found)) {
            Conflict.Skip -> done
            Conflict.Fail -> FileError.AlreadyExists.failed()
            Conflict.Overwrite -> overwritten(placed, found)
        }
    }

    private fun overwritten(placed: Placed, found: FileAttributes): Raw<Unit> {
        val isAtomic = placed.attributes.isRegularFile && !found.isDirectory
        if (isAtomic) return fileCopied(placed, isReplacing = true)
        val target = placed.target
        val cleared = when (found.isDirectory) {
            true -> treeDeleted(target.parent, target.name)
            false -> target.parent.delete(target.name, isDirectory = false)
        }
        return cleared.then { created(placed) }
    }

    private fun created(placed: Placed): Raw<Unit> = when (placed.attributes.type) {
        FileType.Directory -> {
            val permissions = placed.attributes.permissions.takeIf { isKeeping }
            val made = placed.target.parent.createDirectory(placed.target.name, permissions)
            made.then {
                entered(
                    source = placed.source,
                    target = placed.target,
                    relative = placed.relative,
                    attributes = placed.attributes,
                )
            }
        }

        FileType.RegularFile -> {
            fileCopied(placed, isReplacing = false)
        }

        FileType.SymbolicLink -> {
            Leaves.linkCopied(source = placed.source, target = placed.target)
        }

        FileType.Other -> {
            FileError.Unsupported.failed()
        }
    }

    private fun fileCopied(placed: Placed, isReplacing: Boolean): Raw<Unit> = Leaves.fileCopied(
        source = placed.source,
        target = placed.target,
        attributes = placed.attributes,
        isReplacing = isReplacing,
        isKeeping = isKeeping,
    )

    private fun entered(source: Copied, target: Copied, relative: FilePath, attributes: FileAttributes): Raw<Unit> {
        if (frames.size >= limits.maxWalkDepth) return FileError.LimitExceeded.failed()
        return source.parent.openDirectory(source.name, source.isFollowing).then { from ->
            pushed(from = from, target = target, relative = relative, attributes = attributes)
        }
    }

    private fun pushed(
        from: DirectoryHandle,
        target: Copied,
        relative: FilePath,
        attributes: FileAttributes,
    ): Raw<Unit> {
        val opened = target.parent.openDirectory(target.name, isFollowingLinks = false)
        val names = opened.then { from.names(limits.maxListEntries) }
        val to = opened.valueOrNull()
        val listed = names.valueOrNull()
        if (to == null || listed == null) {
            from.close()
            to?.close()
            return names.failure()
        }
        val sorted = listed.sorted().iterator()
        frames.add(
            Frame(
                source = from,
                target = to,
                names = sorted,
                relative = relative,
                origin = target,
                attributes = attributes,
            ),
        )
        return done
    }

    private class Placed(
        val source: Copied,
        val target: Copied,
        val relative: FilePath,
        val attributes: FileAttributes,
    )

    private class Frame(
        val source: DirectoryHandle,
        val target: DirectoryHandle,
        val names: Iterator<String>,
        val relative: FilePath,
        val origin: Copied,
        val attributes: FileAttributes,
    ) {
        fun close() {
            source.close()
            target.close()
        }
    }

    private fun treeDeleted(parent: DirectoryHandle, name: String): Raw<Unit> {
        val deletion = TreeDeletion(limits)
        return deletion.deleted(parent, name).map { }
    }
}
