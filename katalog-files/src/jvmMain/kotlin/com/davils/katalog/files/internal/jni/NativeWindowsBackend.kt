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

package com.davils.katalog.files.internal.jni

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
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.jdk.JdkBackend
import com.davils.katalog.files.internal.windows.NtDisk
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding

@DavilsPlatformBinding
internal object NativeWindowsBackend : FileBackend {
    private val disk: NtDisk = NtDisk(JniNtApi)

    override val style: PathStyle = PathStyle.Windows

    override val capabilities: FilesCapabilities = FilesCapabilities(
        backend = FilesBackend.JdkWithNative,
        isAccessConfined = true,
        isConfined = true,
        hasPosixAttributes = false,
        hasDosAttributes = true,
        isNativeWatch = true,
    )

    override val fallback: FileBackend = JdkBackend

    override fun openDirectory(path: FilePath): Raw<DirectoryHandle> = absolute(path).then(disk::openDirectory)

    override fun searchDirectory(path: FilePath): Raw<DirectoryHandle> = absolute(path).then(disk::searchDirectory)

    override fun absolute(path: FilePath): Raw<FilePath> = JdkBackend.absolute(path)

    override fun realPath(path: FilePath): Raw<FilePath> = absolute(path).then(disk::realPath)

    override fun temporaryDirectory(): Raw<FilePath> = JdkBackend.temporaryDirectory()

    override fun store(path: FilePath): Raw<FileStore> = JdkBackend.store(path)

    override fun roots(): Raw<List<FilePath>> = JdkBackend.roots()

    override fun watch(path: FilePath, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
        absolute(path).then { absolute -> DirectoryChangeWatch.opened(absolute, isRecursive, limits) }
}
