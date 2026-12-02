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

package com.davils.katalog.local.internal.posix

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.directories.toNioPath
import com.davils.katalog.local.internal.host.DirectoryNode
import com.davils.katalog.local.internal.host.DiskApi
import com.davils.katalog.local.internal.host.FileNode
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.OpenMode
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.map
import com.davils.katalog.local.internal.host.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream

@DavilsPlatformBinding
internal object JdkDiskApi : DiskApi {
    override val style: PathStyle = PathStyle.Posix

    override val isCreatingBeneath: Boolean = false

    override fun createRoot(path: HostPath, isOwnerOnly: Boolean): HostResult<Unit> {
        val permissions = PosixAttributes.attributeOf(HostPermission.directory(isOwnerOnly))
        val created = JdkFailures.attempted { Files.createDirectories(path.toNioPath(), permissions) }
        return created.map { }
    }

    override fun openRoot(path: HostPath): HostResult<DirectoryNode> {
        val opened = JdkFailures.attempted { secureRoot(path.toNioPath()) }
        return opened.then { directory -> directory?.let { HostResult.Ok(it) } ?: HostFailure.Unsupported.failed() }
    }

    override fun attributes(parent: DirectoryNode, name: String): HostResult<NodeAttributes> =
        jdk(parent).attributesOf(name)

    override fun openDirectory(parent: DirectoryNode, name: String): HostResult<DirectoryNode> =
        jdk(parent).directoryOf(name)

    override fun openFile(
        parent: DirectoryNode,
        name: String,
        mode: OpenMode,
        isOwnerOnly: Boolean,
    ): HostResult<FileNode> = jdk(parent).fileOf(name, mode, isOwnerOnly)

    override fun createDirectory(parent: DirectoryNode, name: String, isOwnerOnly: Boolean): HostResult<Unit> {
        val permissions = PosixAttributes.attributeOf(HostPermission.directory(isOwnerOnly))
        return rootPathOf(parent).then { root ->
            JdkFailures.attempted { Files.createDirectory(root.resolve(name), permissions) }.map { }
        }
    }

    override fun createLink(parent: DirectoryNode, name: String, target: String): HostResult<Unit> =
        rootPathOf(parent).then { root ->
            JdkFailures.attempted { Files.createSymbolicLink(root.resolve(name), Path.of(target)) }.map { }
        }

    override fun readLink(parent: DirectoryNode, name: String): HostResult<String> = JdkFailures.attempted {
        Files.readSymbolicLink(jdk(parent).path.resolve(name)).toString()
    }

    override fun delete(parent: DirectoryNode, name: String, kind: NodeKind): HostResult<Unit> =
        jdk(parent).deleted(name, kind)

    override fun rename(
        parent: DirectoryNode,
        name: String,
        target: DirectoryNode,
        targetName: String,
    ): HostResult<Unit> = jdk(parent).moved(name, jdk(target), targetName)

    override fun setPermissions(
        parent: DirectoryNode,
        name: String,
        permissions: Set<HostPermission>,
    ): HostResult<Unit> = jdk(parent).permitted(name, permissions)

    private fun jdk(directory: DirectoryNode): JdkDirectory = directory as JdkDirectory

    private fun secureRoot(path: Path): JdkDirectory? {
        val stream = Files.newDirectoryStream(path)
        val secure = stream as? SecureDirectoryStream<Path>
        if (secure == null) stream.close()
        return secure?.let { opened -> JdkDirectory(opened, path, isRoot = true) }
    }

    private fun rootPathOf(directory: DirectoryNode): HostResult<Path> {
        val parent = jdk(directory)
        if (!parent.isRoot) return HostFailure.Unsupported.failed()
        return HostResult.Ok(parent.path)
    }
}
