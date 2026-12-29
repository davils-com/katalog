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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.FilesBackend
import com.davils.katalog.files.FilesCapabilities
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.RootedWatch
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.katalog.files.toFilePath
import com.davils.katalog.files.toNioPath
import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream

private const val TEMPORARY_PROPERTY: String = "java.io.tmpdir"

@DavilsPlatformBinding
internal object JdkBackend : FileBackend {
    override val style: PathStyle = PathStyle.Windows.takeUnless { JdkViews.isDefaultPosix } ?: PathStyle.Posix

    override val capabilities: FilesCapabilities by lazy {
        FilesCapabilities(
            backend = FilesBackend.Jdk,
            isAccessConfined = JdkViews.hasSecureStreams(probes()),
            isConfined = false,
            hasPosixAttributes = JdkViews.isDefaultPosix,
            hasDosAttributes = !JdkViews.isDefaultPosix,
            isNativeWatch = Host.current.system != HostSystem.MacOs,
        )
    }

    override val isReplacingOpenFiles: Boolean get() = JdkViews.isDefaultPosix

    override fun openDirectory(path: FilePath): Raw<DirectoryHandle> = JdkFailures.attempted {
        val nio = path.toNioPath()
        val stream = Files.newDirectoryStream(nio)
        val secure = stream as? SecureDirectoryStream<Path>
        if (secure == null) stream.close()
        JdkDirectory(secure, nio)
    }

    override fun searchDirectory(path: FilePath): Raw<DirectoryHandle> =
        openDirectory(path).recover(FileError.AccessDenied) {
            JdkFailures.attempted { JdkDirectory(stream = null, path = path.toNioPath()) }
        }

    override fun absolute(path: FilePath): Raw<FilePath> = JdkFailures.attempted {
        val nio = path.toNioPath()
        nio.toAbsolutePath().toFilePath()
    }

    override fun isSameFile(first: FilePath, second: FilePath): Raw<Boolean> = JdkFailures.attempted {
        Files.isSameFile(first.toNioPath(), second.toNioPath())
    }

    override fun realPath(path: FilePath): Raw<FilePath> = JdkFailures.attempted {
        val nio = path.toNioPath()
        nio.toRealPath().toFilePath()
    }

    override fun temporaryDirectory(): Raw<FilePath> = JdkFailures.attempted {
        val configured = Path.of(System.getProperty(TEMPORARY_PROPERTY))
        configured.toAbsolutePath().toFilePath()
    }

    override fun store(path: FilePath): Raw<FileStore> = JdkFailures.attempted {
        val store = Files.getFileStore(path.toNioPath())
        FileStore(
            name = store.name(),
            type = store.type(),
            isReadOnly = store.isReadOnly,
            totalSpace = store.totalSpace,
            usableSpace = store.usableSpace,
            unallocatedSpace = store.unallocatedSpace,
        )
    }

    override fun roots(): Raw<List<FilePath>> = JdkFailures.attempted {
        FileSystems.getDefault().rootDirectories.map { root -> root.toFilePath() }
    }

    override fun watch(path: FilePath, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
        RootedWatch.opened(backend = this, root = path) {
            JdkFailures.attemptedRaw { JdkWatch.opened(path.toNioPath(), isRecursive, limits) }
        }

    private fun probes(): List<Path> {
        val temporary = listOfNotNull(System.getProperty(TEMPORARY_PROPERTY))
        val parsed = temporary.mapNotNull { text -> JdkFailures.attempted { Path.of(text) }.valueOrNull() }
        return parsed + FileSystems.getDefault().rootDirectories
    }
}
