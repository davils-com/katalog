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

internal class AbsoluteLocator(private val backend: FileBackend) : Locator {
    override val isConfined: Boolean = false

    fun absoluteOf(path: FilePath): Raw<FilePath> {
        val isForeign = path.style != backend.style
        if (isForeign) return FileError.InvalidPath.failed()
        return when (path.isAbsolute) {
            true -> Raw.Ok(path)
            false -> backend.absolute(path)
        }
    }

    override fun <T> located(target: FilePath, action: (DirectoryHandle, String) -> Raw<T>): Raw<T> =
        absoluteOf(target).then { absolute -> locatedAbsolute(absolute, action) }

    override fun <T> directoryAt(target: FilePath, action: (DirectoryHandle) -> Raw<T>): Raw<T> {
        val opened = absoluteOf(target).then { absolute -> backend.openDirectory(absolute) }
        return opened.then { directory -> directory.using(action) }
    }

    fun <T> locatedAbsolute(absolute: FilePath, action: (DirectoryHandle, String) -> Raw<T>): Raw<T> {
        val name = absolute.name ?: return locatedRoot(absolute, action)
        val parent = absolute.parent ?: absolute
        return backend.openDirectory(parent).then { directory -> directory.using { action(it, name) } }
    }

    private fun <T> locatedRoot(absolute: FilePath, action: (DirectoryHandle, String) -> Raw<T>): Raw<T> =
        backend.openDirectory(absolute).then { root -> root.using { action(it, CURRENT) } }
}
