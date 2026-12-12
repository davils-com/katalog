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

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.LocalFilesConfiguration
import com.davils.katalog.files.WalkEntry

internal class Walker(
    private val configuration: LocalFilesConfiguration,
    private val isFollowingLinks: Boolean,
    private val maxDepth: Int,
) {
    private val frames = ArrayList<Frame>()
    private val entries = ArrayList<WalkEntry>()

    fun walked(parent: DirectoryHandle, name: String, start: FilePath): Raw<List<WalkEntry>> {
        val attributes = parent.attributes(name, isFollowingLinks)
        var outcome = attributes.then { found ->
            visited(parent = parent, name = name, path = start, found = found, depth = 0)
        }
        try {
            while (outcome is Raw.Ok && frames.isNotEmpty()) outcome = step()
        } finally {
            frames.forEach { frame -> frame.directory.close() }
            frames.clear()
        }
        return outcome.map { entries.toList() }
    }

    private fun step(): Raw<Unit> {
        val frame = frames.last()
        if (!frame.names.hasNext()) return closed(frame)
        val name = frame.names.next()
        val path = frame.path.resolve(name)
        return frame.directory.attributes(name, isFollowingLinks).then { found ->
            visited(parent = frame.directory, name = name, path = path, found = found, depth = frames.size)
        }
    }

    private fun closed(frame: Frame): Raw<Unit> {
        frames.removeAt(frames.lastIndex)
        frame.directory.close()
        return done
    }

    private fun visited(
        parent: DirectoryHandle,
        name: String,
        path: FilePath,
        found: FileAttributes,
        depth: Int
    ): Raw<Unit> {
        if (entries.size >= configuration.maxWalkEntries) return FileError.LimitExceeded.failed()
        entries.add(WalkEntry(path = path, attributes = found, depth = depth))
        val isDescending = found.isDirectory && depth < maxDepth
        return when (isDescending) {
            true -> descended(parent = parent, name = name, path = path, key = found.key)
            false -> done
        }
    }

    private fun descended(parent: DirectoryHandle, name: String, path: FilePath, key: FileKey?): Raw<Unit> {
        val isLoop = key != null && frames.any { frame -> frame.key == key }
        if (isLoop) return FileError.LinkLoop.failed()
        return parent.openDirectory(name, isFollowingLinks).then { directory -> listed(directory, path, key) }
    }

    private fun listed(directory: DirectoryHandle, path: FilePath, key: FileKey?): Raw<Unit> {
        val names = directory.names(configuration.maxListEntries)
        if (names is Raw.Failed) directory.close()
        return names.map { found ->
            frames.add(Frame(directory = directory, names = found.sorted().iterator(), path = path, key = key))
        }
    }

    private class Frame(
        val directory: DirectoryHandle,
        val names: Iterator<String>,
        val path: FilePath,
        val key: FileKey?,
    )
}
