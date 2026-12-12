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
import com.davils.katalog.files.FileError

internal class TreeDeletion(private val configuration: DiskLimits) {
    private val frames = ArrayList<Frame>()
    private var count: Int = 0

    fun entryDeleted(parent: DirectoryHandle, name: String): Raw<Int> {
        val found = parent.attributes(name, isFollowingLinks = false)
        if (found.errorOrNull() == FileError.NotFound) return Raw.Ok(0)
        return found.then { attributes ->
            when (attributes.isDirectory) {
                true -> deleted(parent, name)
                false -> counted(parent.delete(name, isDirectory = false)).map { count }
            }
        }
    }

    fun cleared(directory: DirectoryHandle): Raw<Int> = directory.names(configuration.maxListEntries).then { names ->
        val start: Raw<Int> = Raw.Ok(count)
        names.fold(start) { outcome, name -> outcome.then { entryDeleted(directory, name) } }
    }

    fun deleted(parent: DirectoryHandle, name: String): Raw<Int> {
        var outcome = pushed(parent, name)
        try {
            while (outcome is Raw.Ok && frames.isNotEmpty()) outcome = step()
        } finally {
            frames.forEach { frame -> frame.directory.close() }
            frames.clear()
        }
        return outcome.map { count }
    }

    private fun step(): Raw<Unit> {
        val frame = frames.last()
        if (!frame.names.hasNext()) return finished(frame)
        return entered(frame.directory, frame.names.next())
    }

    private fun finished(frame: Frame): Raw<Unit> {
        frames.removeAt(frames.lastIndex)
        frame.directory.close()
        return counted(frame.parent.delete(frame.name, isDirectory = true))
    }

    private fun entered(directory: DirectoryHandle, name: String): Raw<Unit> {
        if (count >= configuration.maxWalkEntries) return FileError.LimitExceeded.failed()
        return directory.attributes(name, isFollowingLinks = false).then { found ->
            when (found.isDirectory) {
                true -> pushed(directory, name)
                false -> counted(directory.delete(name, isDirectory = false))
            }
        }
    }

    private fun pushed(parent: DirectoryHandle, name: String): Raw<Unit> {
        if (frames.size >= configuration.maxWalkDepth) return FileError.LimitExceeded.failed()
        val opened = parent.openDirectory(name, isFollowingLinks = false)
        return opened.then { directory -> listed(directory, parent, name) }
    }

    private fun listed(directory: DirectoryHandle, parent: DirectoryHandle, name: String): Raw<Unit> {
        val names = directory.names(configuration.maxListEntries)
        if (names is Raw.Failed) directory.close()
        return names.map { found ->
            frames.add(Frame(directory = directory, names = found.iterator(), parent = parent, name = name))
        }
    }

    private fun counted(outcome: Raw<Unit>): Raw<Unit> = outcome.map { count++ }

    private class Frame(
        val directory: DirectoryHandle,
        val names: Iterator<String>,
        val parent: DirectoryHandle,
        val name: String,
    )
}
