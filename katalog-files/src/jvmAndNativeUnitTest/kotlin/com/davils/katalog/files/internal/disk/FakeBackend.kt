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
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.FilesBackend
import com.davils.katalog.files.FilesCapabilities
import com.davils.katalog.files.PathStyle

internal class FakeBackend(
    override val style: PathStyle,
    private val directory: DirectoryHandle = FakeDirectory(),
    private val temporary: Raw<FilePath> = FileError.AccessDenied.failed(),
    backend: FilesBackend = FilesBackend.Windows,
    override val fallback: FileBackend? = null,
    private val watched: Raw<WatchHandle> = FileError.Unsupported.failed(),
    isAccessConfined: Boolean = false,
) : FileBackend {
    override val capabilities: FilesCapabilities = FilesCapabilities(
        backend = backend,
        isAccessConfined = isAccessConfined,
        isConfined = false,
        hasPosixAttributes = false,
        hasDosAttributes = true,
        isNativeWatch = false,
    )

    override fun openDirectory(path: FilePath): Raw<DirectoryHandle> = Raw.Ok(directory)

    override fun searchDirectory(path: FilePath): Raw<DirectoryHandle> = openDirectory(path)

    override fun absolute(path: FilePath): Raw<FilePath> = Raw.Ok(path)

    override fun realPath(path: FilePath): Raw<FilePath> = Raw.Ok(path)

    override fun temporaryDirectory(): Raw<FilePath> = temporary

    override fun store(path: FilePath): Raw<FileStore> = FileError.Unsupported.failed()

    override fun roots(): Raw<List<FilePath>> = Raw.Ok(emptyList())

    override fun watch(path: FilePath, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> = watched
}
