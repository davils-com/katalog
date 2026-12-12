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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PosixPermission

internal object DirectoryCreation {
    fun created(spot: Spot, permissions: Set<PosixPermission>?): Raw<Unit> = parentsEnsured(spot, permissions).then {
        spot.located { parent, name -> parent.createDirectory(name, permissions) }
    }

    fun ensured(locator: Locator, target: FilePath, permissions: Set<PosixPermission>?): Raw<Unit> {
        val isFollowing = !locator.isConfined
        val missing = ArrayList<FilePath>()
        var current: FilePath? = target
        while (current != null && current.name != null && !isDirectoryNow(locator, current, isFollowing)) {
            missing.add(current)
            current = current.parent
        }
        return missing.asReversed().fold(done) { result, directory ->
            result.then {
                locator.located(directory) { parent, name ->
                    createdOrExisting(
                        parent = parent,
                        name = name,
                        permissions = permissions,
                        isFollowing = isFollowing,
                    )
                }
            }
        }
    }

    fun parentsEnsured(spot: Spot, permissions: Set<PosixPermission>?): Raw<Unit> {
        val parent = spot.target.parent ?: return done
        return ensured(spot.locator, parent, permissions)
    }

    private fun isDirectoryNow(locator: Locator, path: FilePath, isFollowing: Boolean): Boolean {
        val found = locator.located(path) { parent, name -> parent.attributes(name, isFollowing) }
        return found.valueOrNull()?.isDirectory == true
    }

    private fun createdOrExisting(
        parent: DirectoryHandle,
        name: String,
        permissions: Set<PosixPermission>?,
        isFollowing: Boolean,
    ): Raw<Unit> = parent.createDirectory(name, permissions).recover(FileError.AlreadyExists) {
        parent.attributes(name, isFollowing).then { found ->
            done.takeIf { found.isDirectory } ?: FileError.NotDirectory.failed()
        }
    }
}
