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

import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FilePath

internal class Walker(
    private val limits: DiskLimits,
    private val isFollowingLinks: Boolean,
    private val maxDepth: Int,
    private val isPruned: (FilePath, FileAttributes) -> Boolean,
    private val isSameDirectory: (FilePath, FilePath) -> Boolean,
) {
    private val frames = ArrayList<Frame>()
    private val found = ArrayList<Visit>()
    private var visited: Int = 0

    val isDone: Boolean get() = frames.isEmpty()

    fun started(parent: DirectoryHandle, name: String, start: FilePath): Raw<List<Visit>> {
        val attributes = parent.attributes(name, isFollowingLinks)
        val outcome = attributes.then { entry ->
            visitedEntry(parent = parent, name = name, relative = start, attributes = entry, depth = 0)
        }
        return collected(outcome)
    }

    fun batch(size: Int): Raw<List<Visit>> {
        var outcome: Raw<Unit> = done
        while (outcome is Raw.Ok && frames.isNotEmpty() && found.size < size) outcome = step()
        return collected(outcome)
    }

    fun close() {
        frames.forEach { frame -> frame.directory.close() }
        frames.clear()
    }

    private fun collected(outcome: Raw<Unit>): Raw<List<Visit>> {
        if (outcome is Raw.Failed) close()
        val batch = found.toList()
        found.clear()
        return outcome.map { batch }
    }

    private fun step(): Raw<Unit> {
        val frame = frames.last()
        if (!frame.names.hasNext()) return closed(frame)
        val name = frame.names.next()
        val relative = frame.relative.resolve(name)
        val depth = frames.size
        val outcome = frame.directory.attributes(name, isFollowingLinks).then { entry ->
            visitedEntry(parent = frame.directory, name = name, relative = relative, attributes = entry, depth = depth)
        }
        return outcome.recover(FileError.NotFound) { done }
    }

    private fun closed(frame: Frame): Raw<Unit> {
        frames.removeAt(frames.lastIndex)
        frame.directory.close()
        return done
    }

    private fun visitedEntry(
        parent: DirectoryHandle,
        name: String,
        relative: FilePath,
        attributes: FileAttributes,
        depth: Int,
    ): Raw<Unit> {
        if (visited >= limits.maxWalkEntries) return FileError.LimitExceeded.failed()
        visited++
        val isKept = !isPruned(relative, attributes)
        if (isKept) found.add(Visit(relative = relative, attributes = attributes, depth = depth))
        val isDescending = isKept && attributes.isDirectory && depth < maxDepth
        return when (isDescending) {
            true -> descended(parent = parent, name = name, relative = relative, key = attributes.key)
            false -> done
        }
    }

    private fun descended(parent: DirectoryHandle, name: String, relative: FilePath, key: FileKey?): Raw<Unit> {
        val isKnown = key != null && frames.any { frame -> frame.key == key }
        val isRevisited = key == null && isFollowingLinks && isOnBranch(relative)
        if (isKnown || isRevisited) return FileError.LinkLoop.failed()
        return parent.openDirectory(name, isFollowingLinks).then { directory -> listed(directory, relative, key) }
    }

    private fun isOnBranch(relative: FilePath): Boolean =
        frames.any { frame -> isSameDirectory(frame.relative, relative) }

    private fun listed(directory: DirectoryHandle, relative: FilePath, key: FileKey?): Raw<Unit> {
        val names = directory.names(limits.maxListEntries)
        if (names is Raw.Failed) directory.close()
        return names.map { listed ->
            frames.add(Frame(directory = directory, names = listed.sorted().iterator(), relative = relative, key = key))
        }
    }

    class Visit(val relative: FilePath, val attributes: FileAttributes, val depth: Int)

    private class Frame(
        val directory: DirectoryHandle,
        val names: Iterator<String>,
        val relative: FilePath,
        val key: FileKey?,
    )
}
