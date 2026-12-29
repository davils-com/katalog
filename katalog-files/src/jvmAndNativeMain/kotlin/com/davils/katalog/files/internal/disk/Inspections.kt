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

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.PosixPermission

private const val HIDDEN_PREFIX: String = "."

internal object Inspections {
    private val writeBits: Set<PosixPermission> =
        setOf(PosixPermission.OwnerWrite, PosixPermission.GroupWrite, PosixPermission.OthersWrite)

    fun attributes(spot: Spot, isFollowing: Boolean): Raw<FileAttributes> =
        spot.inspected { parent, name -> parent.attributes(name, isFollowing) }

    fun exists(spot: Spot, isFollowing: Boolean): Raw<Boolean> {
        val found = attributes(spot, isFollowing).map { true }
        return found.recover(FileError.NotFound) { Raw.Ok(false) }
    }

    fun access(spot: Spot, mode: AccessMode): Raw<Boolean> {
        val granted = spot.inspected { parent, name -> parent.access(name, mode) }
        return granted.recover(FileError.NotFound) { Raw.Ok(false) }
    }

    fun isHidden(spot: Spot): Raw<Boolean> {
        val name = spot.path.name.orEmpty()
        if (spot.path.style == PathStyle.Posix) return Raw.Ok(name.startsWith(HIDDEN_PREFIX))
        return attributes(spot, isFollowing = false).map { found ->
            found.dosAttributes?.contains(DosAttribute.Hidden) == true
        }
    }

    fun isSame(first: Spot, second: Spot, isFollowing: Boolean): Raw<Boolean> {
        if (first == second) return Raw.Ok(true)
        return attributes(first, isFollowing).then { found ->
            attributes(second, isFollowing).then { other ->
                val isKeyed = found.key != null || other.key != null
                when (isKeyed || !isFollowing) {
                    true -> Raw.Ok(found.key != null && found.key == other.key)
                    false -> isSameFile(first, second)
                }
            }
        }
    }

    private fun isSameFile(first: Spot, second: Spot): Raw<Boolean> = first.absolute().then { path ->
        second.absolute().then { other -> first.backend.isSameFile(first = path, second = other) }
    }

    fun realPath(spot: Spot): Raw<FilePath> = spot.absolute().then { absolute -> spot.backend.realPath(absolute) }

    fun deleted(spot: Spot): Raw<Unit> = spot.located { parent, name ->
        parent.attributes(name, isFollowingLinks = false).then { found -> parent.delete(name, found.isDirectory) }
    }

    fun deletedIfExists(spot: Spot): Raw<Boolean> {
        val outcome = deleted(spot).map { true }
        return outcome.recover(FileError.NotFound) { Raw.Ok(false) }
    }

    fun readOnly(spot: Spot, isReadOnly: Boolean): Raw<Unit> = spot.located { parent, name ->
        when (spot.path.style) {
            PathStyle.Windows -> {
                parent.setDosAttribute(
                    name = name,
                    attribute = DosAttribute.ReadOnly,
                    isEnabled = isReadOnly,
                    isFollowingLinks = false,
                )
            }

            PathStyle.Posix -> {
                parent.attributes(name, isFollowingLinks = false).then { found ->
                    writable(parent = parent, name = name, found = found, isReadOnly = isReadOnly)
                }
            }
        }
    }

    fun renamed(source: Spot, target: Spot, isReplacing: Boolean): Raw<Unit> =
        source.located { sourceParent, sourceName ->
            target.located { targetParent, targetName ->
                sourceParent.rename(
                    name = sourceName,
                    target = targetParent,
                    targetName = targetName,
                    isReplacing = isReplacing,
                )
            }
        }

    private fun writable(parent: DirectoryHandle, name: String, found: FileAttributes, isReadOnly: Boolean): Raw<Unit> {
        val current = found.permissions ?: return FileError.Unsupported.failed()
        val next = when (isReadOnly) {
            true -> current - writeBits
            false -> current + PosixPermission.OwnerWrite
        }
        return parent.setPermissions(name, next, isFollowingLinks = false)
    }
}
