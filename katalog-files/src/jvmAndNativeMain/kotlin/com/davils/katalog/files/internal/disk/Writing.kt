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

import com.davils.katalog.files.Existing
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.OpenOption
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.WriteOptions
import kotlin.time.Instant

internal object Writing {
    private val appending: Set<OpenOption> = setOf(OpenOption.Append, OpenOption.Create, OpenOption.NoFollowLinks)
    private val touching: Set<OpenOption> = setOf(OpenOption.Write, OpenOption.Create, OpenOption.NoFollowLinks)

    fun written(spot: Spot, options: WriteOptions, fill: (FileHandle) -> Raw<Unit>): Raw<Boolean> {
        val directories = PosixPermission.OWNER_ONLY_DIRECTORY.takeIf { options.isOwnerOnly }
        val parents = when (options.isCreatingParents) {
            true -> DirectoryCreation.parentsEnsured(spot, directories)
            false -> done
        }
        return parents.then {
            spot.located { parent, name ->
                when (options.isFast) {
                    true -> inPlace(parent = parent, name = name, options = options, fill = fill)
                    false -> staged(parent = parent, name = name, options = options, fill = fill)
                }
            }
        }
    }

    fun bytesWritten(spot: Spot, options: WriteOptions, bytes: ByteArray): Raw<Boolean> =
        written(spot, options) { handle ->
            Transfers.written(to = handle, position = 0, source = bytes, isAppending = false)
        }

    fun appended(spot: Spot, bytes: ByteArray): Raw<Unit> = spot.located { parent, name ->
        parent.openFile(name, OpenRequest.of(appending, permissions = null)).then { handle ->
            handle.using { opened -> Transfers.written(to = opened, position = 0, source = bytes, isAppending = true) }
        }
    }

    fun touched(spot: Spot, now: Instant): Raw<Unit> = spot.located { parent, name ->
        val opened = parent.openFile(name, OpenRequest.of(touching, permissions = null))
        val change = TimesChange(lastModified = now, lastAccess = now, creation = null)
        val created = opened.then { handle -> handle.using { done } }
        created.then { parent.setTimes(name, change, isFollowingLinks = false) }
    }

    fun staged(
        parent: DirectoryHandle,
        name: String,
        options: WriteOptions,
        fill: (FileHandle) -> Raw<Unit>,
    ): Raw<Boolean> {
        val existing = parent.attributes(name, isFollowingLinks = false).valueOrNull()
        val isKept = options.existing == Existing.Keep && existing != null
        if (isKept) return Raw.Ok(false)
        val kept = existing?.takeIf { found -> found.isRegularFile }?.permissions
        val permissions = PosixPermission.OWNER_ONLY_FILE.takeIf { options.isOwnerOnly } ?: kept
        val stage = Stage(parent = parent, name = name, permissions = permissions, isKeeping = !options.isOwnerOnly)
        val committed = stage.committed(isReplacing = options.existing == Existing.Replace, fill = fill).map { true }
        return committed.recover(FileError.AlreadyExists) { keptOr(options, committed) }
    }

    fun replaced(
        parent: DirectoryHandle,
        name: String,
        found: FileAttributes,
        fill: (FileHandle) -> Raw<Unit>,
    ): Raw<Unit> {
        val stage = Stage(parent = parent, name = name, permissions = found.permissions, isKeeping = true)
        return stage.committed(isReplacing = true, fill = fill)
    }

    private fun inPlace(
        parent: DirectoryHandle,
        name: String,
        options: WriteOptions,
        fill: (FileHandle) -> Raw<Unit>,
    ): Raw<Boolean> {
        val isReplacing = options.existing == Existing.Replace
        val creation = OpenOption.Create.takeIf { isReplacing } ?: OpenOption.CreateNew
        val request = OpenRequest.of(
            options = setOf(OpenOption.Write, creation, OpenOption.Truncate, OpenOption.NoFollowLinks),
            permissions = PosixPermission.OWNER_ONLY_FILE.takeIf { options.isOwnerOnly },
        )
        val opened = parent.openFile(name, request)
        val written = opened.then { handle -> handle.using(fill) }.map { true }
        return written.recover(FileError.AlreadyExists) { keptOr(options, written) }
    }

    private fun keptOr(options: WriteOptions, failed: Raw<Boolean>): Raw<Boolean> =
        Raw.Ok(false).takeIf { options.existing == Existing.Keep } ?: failed
}
