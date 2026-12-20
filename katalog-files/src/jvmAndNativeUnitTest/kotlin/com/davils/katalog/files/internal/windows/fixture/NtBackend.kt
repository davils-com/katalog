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

package com.davils.katalog.files.internal.windows.fixture

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.FilesBackend
import com.davils.katalog.files.FilesCapabilities
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.windows.NtDisk

internal class NtBackend(api: FakeNtApi) : FileBackend {
    private val disk = NtDisk(api)

    override val style: PathStyle = PathStyle.Windows

    override val capabilities: FilesCapabilities = FilesCapabilities(
        backend = FilesBackend.Windows,
        isAccessConfined = true,
        isConfined = true,
        hasPosixAttributes = false,
        hasDosAttributes = true,
        isNativeWatch = false,
    )

    override fun openDirectory(path: FilePath): Raw<DirectoryHandle> = disk.openDirectory(path)

    override fun searchDirectory(path: FilePath): Raw<DirectoryHandle> = disk.searchDirectory(path)

    override fun absolute(path: FilePath): Raw<FilePath> = Raw.Ok(path)

    override fun realPath(path: FilePath): Raw<FilePath> = disk.realPath(path)

    override fun temporaryDirectory(): Raw<FilePath> = FileError.Unsupported.failed()

    override fun store(path: FilePath): Raw<FileStore> = FileError.Unsupported.failed()

    override fun roots(): Raw<List<FilePath>> = Raw.Ok(emptyList())

    override fun watch(path: FilePath, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
        FileError.Unsupported.failed()
}
