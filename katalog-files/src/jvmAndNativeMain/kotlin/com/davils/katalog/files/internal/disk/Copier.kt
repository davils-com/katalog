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

import com.davils.katalog.files.CopyOption
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.LocalFilesConfiguration
import com.davils.katalog.files.MoveOption
import com.davils.katalog.files.PosixPermission

internal object Copier {
    private val moveCopy: Set<CopyOption> = setOf(CopyOption.CopyAttributes, CopyOption.NoFollowLinks)

    fun copied(source: Entry, target: Entry, options: Set<CopyOption>): Raw<Unit> {
        val isFollowing = CopyOption.NoFollowLinks !in options
        return source.parent.attributes(source.name, isFollowing).then { found ->
            val isReplacing = CopyOption.ReplaceExisting in options
            cleared(target, isReplacing).then {
                created(source = source, target = target, found = found, options = options)
            }
        }
    }

    fun moved(source: Entry, target: Entry, options: Set<MoveOption>): Raw<Unit> {
        val isReplacing = MoveOption.ReplaceExisting in options
        val renamed = source.parent.rename(
            name = source.name,
            target = target.parent,
            targetName = target.name,
            isReplacing = isReplacing,
        )
        val isCopying = renamed.errorOrNull() == FileError.CrossDevice && MoveOption.AtomicMove !in options
        if (!isCopying) return renamed
        val copyOptions = moveCopy + setOfNotNull(CopyOption.ReplaceExisting.takeIf { isReplacing })
        return copied(source, target, copyOptions).then { removedAfterCopy(source, target) }
    }

    fun deletedTree(parent: DirectoryHandle, name: String, configuration: LocalFilesConfiguration): Raw<Int> {
        val found = parent.attributes(name, isFollowingLinks = false)
        if (found.errorOrNull() == FileError.NotFound) return Raw.Ok(0)
        return found.then { attributes ->
            when (attributes.isDirectory) {
                true -> TreeDeletion(configuration).deleted(parent, name)
                false -> parent.delete(name, isDirectory = false).map { 1 }
            }
        }
    }

    private fun cleared(target: Entry, isReplacing: Boolean): Raw<Unit> {
        if (!isReplacing) return done
        val found = target.parent.attributes(target.name, isFollowingLinks = false)
        val deleted = found.then { attributes -> target.parent.delete(target.name, attributes.isDirectory) }
        return deleted.recover(FileError.NotFound) { done }
    }

    private fun created(source: Entry, target: Entry, found: FileAttributes, options: Set<CopyOption>): Raw<Unit> {
        val isKeeping = CopyOption.CopyAttributes in options
        val permissions = found.permissions.takeIf { isKeeping }
        val made = when (found.type) {
            FileType.Directory -> {
                target.parent.createDirectory(target.name, permissions)
            }

            FileType.SymbolicLink -> {
                val text = source.parent.readSymbolicLink(source.name)
                text.then { read -> target.parent.createSymbolicLink(name = target.name, target = read) }
            }

            FileType.RegularFile -> {
                contentCopied(
                    source = source,
                    target = target,
                    permissions = permissions,
                    isFollowing = CopyOption.NoFollowLinks !in options,
                )
            }

            FileType.Other -> {
                FileError.Unsupported.failed()
            }
        }
        val isLink = found.type == FileType.SymbolicLink
        return made.then { kept(target, found, isKeeping && !isLink) }
    }

    private fun contentCopied(
        source: Entry,
        target: Entry,
        permissions: Set<PosixPermission>?,
        isFollowing: Boolean
    ): Raw<Unit> {
        val reading = OpenRequest.read(isFollowingLinks = isFollowing)
        val writing = OpenRequest.createNew(permissions)
        return source.parent.openFile(source.name, reading).then { from ->
            from.using {
                target.parent.openFile(target.name, writing).then { to -> to.using { Transfers.copied(from, it) } }
            }
        }
    }

    private fun kept(target: Entry, found: FileAttributes, isKeeping: Boolean): Raw<Unit> {
        if (!isKeeping) return done
        val change = TimesChange(lastModified = found.lastModified, lastAccess = found.lastAccess, creation = null)
        val timed = target.parent.setTimes(target.name, change, isFollowingLinks = false)
        val permitted = found.permissions?.let { permissions ->
            timed.then { target.parent.setPermissions(target.name, permissions, isFollowingLinks = false) }
        }
        return permitted ?: timed
    }

    private fun removedAfterCopy(source: Entry, target: Entry): Raw<Unit> {
        val found = source.parent.attributes(source.name, isFollowingLinks = false)
        val removed = found.then { attributes -> source.parent.delete(source.name, attributes.isDirectory) }
        if (removed is Raw.Failed) {
            val copy = target.parent.attributes(target.name, isFollowingLinks = false)
            copy.then { attributes -> target.parent.delete(target.name, attributes.isDirectory) }
        }
        return removed
    }

    class Entry(val parent: DirectoryHandle, val name: String)
}
