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
import com.davils.katalog.files.PosixPermission

internal class Stage(
    private val parent: DirectoryHandle,
    private val name: String,
    private val permissions: Set<PosixPermission>?,
    private val isKeeping: Boolean,
) {
    private val staging: String = StagingNames.next()

    fun committed(isReplacing: Boolean, fill: (FileHandle) -> Raw<Unit>): Raw<Unit> {
        var isFilled = false
        val written = try {
            filled(fill).also { isFilled = true }
        } finally {
            if (!isFilled) parent.delete(staging, isDirectory = false)
        }
        val renamed = written.then {
            parent.rename(name = staging, target = parent, targetName = name, isReplacing = isReplacing)
        }
        val isOwnStage = renamed is Raw.Failed && written.errorOrNull() != FileError.AlreadyExists
        if (isOwnStage) parent.delete(staging, isDirectory = false)
        return renamed.then { parent.sync().recover(FileError.Unsupported) { done } }
    }

    private fun filled(fill: (FileHandle) -> Raw<Unit>): Raw<Unit> {
        val opened = parent.openFile(staging, OpenRequest.createNew(permissions))
        val written = opened.then { handle ->
            handle.using { file -> fill(file).then { file.sync(isMetadata = true) } }
        }
        val granted = permissions?.takeIf { isKeeping }
        return granted?.let { kept -> written.then { permitted(kept) } } ?: written
    }

    private fun permitted(kept: Set<PosixPermission>): Raw<Unit> =
        parent.setPermissions(staging, kept, isFollowingLinks = false).recover(FileError.Unsupported) { done }
}
