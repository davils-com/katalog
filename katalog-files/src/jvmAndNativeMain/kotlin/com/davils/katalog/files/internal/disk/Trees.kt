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

import com.davils.katalog.files.CopyOptions
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.MoveOptions
import com.davils.katalog.files.internal.disk.Leaves.Copied

internal object Trees {
    fun copied(source: Spot, target: Spot, options: CopyOptions, isFollowingRoot: Boolean): Raw<Int> {
        val decide = { relative: FilePath, found: FileAttributes ->
            options.conflictOf(target.child(relative).typed(found))
        }
        val copy = TreeCopy(limits = source.limits, isKeeping = options.isKeepingAttributes, conflictOf = decide)
        return prepared(source, target, options.isCreatingParents).then {
            source.inspected { sourceParent, sourceName ->
                target.located { targetParent, targetName ->
                    copy.copied(
                        source = Copied(parent = sourceParent, name = sourceName, isFollowing = isFollowingRoot),
                        target = Copied(parent = targetParent, name = targetName),
                        root = emptyOf(source),
                    )
                }
            }
        }
    }

    fun moved(source: Spot, target: Spot, options: MoveOptions): Raw<Unit> {
        val parents = parentsOf(target, options.isCreatingParents)
        val renamed = parents.then { Inspections.renamed(source, target, isReplacing = options.isOverwriting) }
        val isCopying = renamed.errorOrNull() == FileError.CrossDevice && options.isCopyAllowed
        if (!isCopying) return renamed
        return copiedAcross(source = source, target = target, isOverwriting = options.isOverwriting)
    }

    fun synced(source: Spot, mirror: Spot, isDeleting: Boolean): Raw<Int> {
        val sync = TreeSync(limits = source.limits, isDeleting = isDeleting)
        return prepared(source, mirror, isCreatingParents = true).then {
            source.inspected { sourceParent, sourceName ->
                mirror.located { mirrorParent, mirrorName ->
                    sync.synced(
                        source = Copied(sourceParent, sourceName, isFollowing = source.isFollowingReads),
                        mirror = Copied(parent = mirrorParent, name = mirrorName),
                    )
                }
            }
        }
    }

    fun deleted(spot: Spot): Raw<Int> =
        spot.located { parent, name -> TreeDeletion(spot.limits).entryDeleted(parent, name) }

    fun cleared(spot: Spot): Raw<Int> = spot.directory { directory -> TreeDeletion(spot.limits).cleared(directory) }

    private fun copiedAcross(source: Spot, target: Spot, isOverwriting: Boolean): Raw<Unit> {
        val options = CopyOptions()
        options.keepAttributes()
        if (isOverwriting) options.overwrite()
        val copied = copied(source = source, target = target, options = options, isFollowingRoot = false)
        val removed = copied.then { deleted(source) }
        if (removed is Raw.Failed && copied is Raw.Ok) deleted(target)
        return removed.map { }
    }

    private fun prepared(source: Spot, target: Spot, isCreatingParents: Boolean): Raw<Unit> =
        parentsOf(target, isCreatingParents).then {
            insideChecked(source, target)
        }

    private fun parentsOf(target: Spot, isCreatingParents: Boolean): Raw<Unit> = when (isCreatingParents) {
        true -> DirectoryCreation.parentsEnsured(target, permissions = null)
        false -> done
    }

    private fun insideChecked(source: Spot, target: Spot): Raw<Unit> = source.absolute().then { from ->
        target.absolute().then { to ->
            val isInside = to.normalized().startsWith(from.normalized())
            val found = Inspections.attributes(source, source.isFollowingReads).valueOrNull()
            val isDirectory = found?.isDirectory == true
            FileError.InvalidPath.failed().takeIf { isInside && isDirectory } ?: done
        }
    }

    private fun emptyOf(spot: Spot): FilePath = FilePath.parse(text = "", style = spot.path.style)
}
