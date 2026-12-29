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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.FilesBackend
import com.davils.katalog.files.FilesCapabilities
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.disk.PolledWatch
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.RootedWatch
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding

private const val ROOT: String = "/"

@DavilsPlatformBinding
internal class PosixBackend(
    private val api: PosixApi,
    kind: FilesBackend = FilesBackend.Posix,
    override val fallback: FileBackend? = null,
) : FileBackend {
    override val style: PathStyle = PathStyle.Posix

    override val capabilities: FilesCapabilities = FilesCapabilities(
        backend = kind,
        isAccessConfined = true,
        isConfined = true,
        hasPosixAttributes = true,
        hasDosAttributes = false,
        isNativeWatch = api.system.isNativeWatch,
    )

    override fun openDirectory(path: FilePath): Raw<DirectoryHandle> = handleOf(api.entries.openDirectory("$path"))

    override fun searchDirectory(path: FilePath): Raw<DirectoryHandle> = handleOf(api.entries.searchDirectory("$path"))

    override fun absolute(path: FilePath): Raw<FilePath> {
        val current = api.system.currentDirectory().then(::parsed)
        return current.map { directory -> directory.resolve(path) }
    }

    override fun realPath(path: FilePath): Raw<FilePath> = api.system.realPath(path.toString()).then(::parsed)

    override fun temporaryDirectory(): Raw<FilePath> = parsed(api.system.temporaryDirectory())

    override fun store(path: FilePath): Raw<FileStore> = api.system.store(path.toString())

    override fun roots(): Raw<List<FilePath>> = parsed(ROOT).map { root -> listOf(root) }

    override fun watch(path: FilePath, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
        when (api.system.isNativeWatch) {
            true -> {
                RootedWatch.opened(backend = this, root = path) {
                    api.system.watch(path.toString(), isRecursive, limits)
                }
            }

            false -> {
                PolledWatch.opened(
                    backend = this,
                    path = path,
                    isRecursive = isRecursive,
                    limits = limits,
                    sleeper = api.system::pause,
                )
            }
        }

    private fun handleOf(opened: Raw<Int>): Raw<DirectoryHandle> =
        opened.map { descriptor -> PosixDirectory(api, descriptor) }

    private fun parsed(text: String): Raw<FilePath> {
        val path = FilePath.parseOrNull(text, PathStyle.Posix) ?: return FileError.InvalidPath.failed()
        return Raw.Ok(path)
    }
}
