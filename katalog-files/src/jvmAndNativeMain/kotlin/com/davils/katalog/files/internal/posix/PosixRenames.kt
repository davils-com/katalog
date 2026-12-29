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

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then

internal class PosixRenames(private val entries: PosixEntries) {
    fun renamed(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean,
    ): Raw<Unit> {
        val renamed = entries.renameAt(
            directory = directory,
            name = name,
            targetDirectory = targetDirectory,
            targetName = targetName,
            isReplacing = isReplacing,
        )
        val isRefused = !isReplacing && renamed is Raw.Failed && renamed.code in entries.renameRefusals
        if (!isRefused) return renamed
        return linked(directory = directory, name = name, targetDirectory = targetDirectory, targetName = targetName)
    }

    private fun linked(directory: Int, name: String, targetDirectory: Int, targetName: String): Raw<Unit> =
        entries.statAt(directory, name, isFollowingLinks = false).then { found ->
            val placed = when (found.type == FileType.RegularFile) {
                true -> {
                    hardLinked(
                        directory = directory,
                        name = name,
                        targetDirectory = targetDirectory,
                        targetName = targetName,
                    )
                }

                false -> {
                    FileError.Unsupported.failed()
                }
            }
            placed.then { entries.unlinkAt(directory, name, isDirectory = false) }
        }

    private fun hardLinked(directory: Int, name: String, targetDirectory: Int, targetName: String): Raw<Unit> {
        val linked = entries.linkAt(
            sourceDirectory = directory,
            sourceName = name,
            directory = targetDirectory,
            name = targetName,
        )
        val code = (linked as? Raw.Failed)?.code
        val isRefused = code in entries.linkRefusals
        return FileError.Unsupported.failed(code).takeIf { isRefused } ?: linked
    }
}
