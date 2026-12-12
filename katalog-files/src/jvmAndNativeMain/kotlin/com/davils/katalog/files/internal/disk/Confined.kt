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

private const val CURRENT: String = "."
private const val PARENT: String = ".."

internal object Confined {
    fun namesOf(path: FilePath): Raw<List<String>> {
        val isBreach = path.isAbsolute || path.rootPath != null || PARENT in path.names
        if (isBreach) return FileError.ConfinementBreach.failed()
        return Raw.Ok(path.names.filter { name -> name != CURRENT })
    }

    fun <T> located(root: DirectoryHandle, path: FilePath, action: (DirectoryHandle, String) -> Raw<T>): Raw<T> =
        namesOf(path).then { names -> walked(root, names, action) }

    fun <T> directoryAt(root: DirectoryHandle, path: FilePath, action: (DirectoryHandle) -> Raw<T>): Raw<T> =
        namesOf(path).then { names -> descended(root, names, action) }

    private fun <T> walked(
        root: DirectoryHandle,
        names: List<String>,
        action: (DirectoryHandle, String) -> Raw<T>
    ): Raw<T> {
        val last = names.lastOrNull() ?: return action(root, CURRENT)
        return descended(root, names.dropLast(1)) { parent -> action(parent, last) }
    }

    fun <T> descended(root: DirectoryHandle, names: List<String>, action: (DirectoryHandle) -> Raw<T>): Raw<T> {
        var current = root
        var owned: DirectoryHandle? = null
        try {
            for (name in names) {
                val next = current.openDirectory(name, isFollowingLinks = false)
                owned?.close()
                owned = null
                val child = next.valueOrNull() ?: return next.failure()
                current = child
                owned = child
            }
            return action(current)
        } finally {
            owned?.close()
        }
    }
}
