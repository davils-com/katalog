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
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.Leaves.Copied

internal class TreeSync(private val limits: DiskLimits, private val isDeleting: Boolean) {
    private val frames = ArrayList<Frame>()
    private var visited: Int = 0
    private var changed: Int = 0

    fun synced(source: Copied, mirror: Copied): Raw<Int> {
        val found = mirror.parent.attributes(mirror.name, isFollowingLinks = false).orNullIfMissing()
        val made = found.then { attributes ->
            attributes?.let { present -> done.takeIf { present.isDirectory } ?: FileError.NotDirectory.failed() }
                ?: mirror.parent.createDirectory(mirror.name, permissions = null).map { changed += 1 }
        }
        var outcome = made.then { entered(source, mirror) }
        try {
            while (outcome is Raw.Ok && frames.isNotEmpty()) outcome = step()
        } finally {
            frames.forEach { frame -> frame.close() }
            frames.clear()
        }
        return outcome.map { changed }
    }

    private fun step(): Raw<Unit> {
        val frame = frames.last()
        if (!frame.names.hasNext()) return finished(frame)
        val name = frame.names.next()
        val source = Copied(parent = frame.source, name = name)
        return entrySynced(source = source, mirror = Copied(parent = frame.mirror, name = name))
    }

    private fun finished(frame: Frame): Raw<Unit> {
        val surplus = when (isDeleting) {
            true -> frame.mirrorNames.filter { name -> name !in frame.sourceNames }
            false -> emptyList()
        }
        val deletion = TreeDeletion(limits)
        val deleted = surplus.fold(done) { outcome, name ->
            outcome.then { deletion.entryDeleted(frame.mirror, name).map { changed += 1 } }
        }
        frames.removeAt(frames.lastIndex)
        frame.close()
        return deleted
    }

    private fun entrySynced(source: Copied, mirror: Copied): Raw<Unit> {
        if (visited >= limits.maxWalkEntries) return FileError.LimitExceeded.failed()
        visited++
        return source.parent.attributes(source.name, isFollowingLinks = false).then { attributes ->
            val present = mirror.parent.attributes(mirror.name, isFollowingLinks = false)
            present.orNullIfMissing().then { found ->
                found?.let { kept ->
                    compared(source = source, mirror = mirror, attributes = attributes, found = kept)
                } ?: created(source, mirror, attributes)
            }
        }
    }

    private fun compared(source: Copied, mirror: Copied, attributes: FileAttributes, found: FileAttributes): Raw<Unit> {
        val isRetyped = attributes.type != found.type
        if (isRetyped) return replaced(source = source, mirror = mirror, attributes = attributes, found = found)
        return when (attributes.type) {
            FileType.Directory -> entered(source, mirror)
            FileType.RegularFile -> fileSynced(source = source, mirror = mirror, attributes = attributes, found = found)
            FileType.SymbolicLink -> linkSynced(source, mirror, attributes)
            FileType.Other -> done
        }
    }

    private fun replaced(source: Copied, mirror: Copied, attributes: FileAttributes, found: FileAttributes): Raw<Unit> {
        val deleted = when (found.isDirectory) {
            true -> treeDeleted(mirror.parent, mirror.name)
            false -> mirror.parent.delete(mirror.name, isDirectory = false)
        }
        return deleted.then { created(source, mirror, attributes) }
    }

    private fun fileSynced(
        source: Copied,
        mirror: Copied,
        attributes: FileAttributes,
        found: FileAttributes,
    ): Raw<Unit> {
        val isSame = attributes.size == found.size && attributes.lastModified == found.lastModified
        if (isSame) return done
        val copied = Leaves.fileCopied(
            source = source,
            target = mirror,
            attributes = attributes,
            isReplacing = true,
            isKeeping = true,
        )
        return copied.map { changed += 1 }
    }

    private fun linkSynced(source: Copied, mirror: Copied, attributes: FileAttributes): Raw<Unit> {
        val text = source.parent.readSymbolicLink(source.name)
        return text.then { wanted ->
            mirror.parent.readSymbolicLink(mirror.name).then { current ->
                done.takeIf { current == wanted }
                    ?: replaced(source = source, mirror = mirror, attributes = attributes, found = attributes)
            }
        }
    }

    private fun created(source: Copied, mirror: Copied, attributes: FileAttributes): Raw<Unit> {
        val made = when (attributes.type) {
            FileType.Directory -> {
                val permissions = attributes.permissions
                mirror.parent.createDirectory(mirror.name, permissions).then { entered(source, mirror) }
            }

            FileType.RegularFile -> {
                Leaves.fileCopied(
                    source = source,
                    target = mirror,
                    attributes = attributes,
                    isReplacing = false,
                    isKeeping = true,
                )
            }

            FileType.SymbolicLink -> {
                Leaves.linkCopied(source, mirror)
            }

            FileType.Other -> {
                FileError.Unsupported.failed()
            }
        }
        return made.map { changed += 1 }
    }

    private fun entered(source: Copied, mirror: Copied): Raw<Unit> {
        if (frames.size >= limits.maxWalkDepth) return FileError.LimitExceeded.failed()
        return source.parent.openDirectory(source.name, source.isFollowing).then { from ->
            val opened = mirror.parent.openDirectory(mirror.name, isFollowingLinks = false)
            pushed(from = from, opened = opened)
        }
    }

    private fun pushed(from: DirectoryHandle, opened: Raw<DirectoryHandle>): Raw<Unit> {
        val sourceNames = opened.then { from.names(limits.maxListEntries) }
        val mirrorNames = sourceNames.then { opened.then { to -> to.names(limits.maxListEntries) } }
        val to = opened.valueOrNull()
        val listed = sourceNames.valueOrNull()
        val held = mirrorNames.valueOrNull()
        if (to == null || listed == null || held == null) {
            from.close()
            to?.close()
            return mirrorNames.failure()
        }
        frames.add(Frame(source = from, mirror = to, sourceNames = listed.sorted(), mirrorNames = held))
        return done
    }

    private class Frame(
        val source: DirectoryHandle,
        val mirror: DirectoryHandle,
        sourceNames: List<String>,
        val mirrorNames: List<String>,
    ) {
        val sourceNames: Set<String> = sourceNames.toHashSet()

        val names: Iterator<String> = sourceNames.iterator()

        fun close() {
            source.close()
            mirror.close()
        }
    }

    private fun treeDeleted(parent: DirectoryHandle, name: String): Raw<Unit> {
        val deletion = TreeDeletion(limits)
        return deletion.deleted(parent, name).map { }
    }
}
