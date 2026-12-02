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

import com.davils.katalog.local.internal.host.DirectoryNode
import com.davils.katalog.local.internal.host.FileNode
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.OpenMode
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.channels.FileChannel
import java.nio.file.LinkOption
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFileAttributeView

@DavilsPlatformBinding
internal class JdkDirectory(
    private val stream: SecureDirectoryStream<Path>,
    val path: Path,
    val isRoot: Boolean,
) : DirectoryNode {
    override fun names(limit: Int): HostResult<List<String>> {
        val listed = JdkFailures.attempted { namesUpTo(limit + 1) }
        return listed.then { names -> bounded(names, limit) }
    }

    override fun attributes(): HostResult<NodeAttributes> = JdkFailures.attempted {
        val attributes = stream.getFileAttributeView(PosixFileAttributeView::class.java).readAttributes()
        PosixAttributes.of(attributes)
    }

    override fun sync(): HostResult<Unit> = JdkFailures.attempted {
        val channel = stream.newByteChannel(SELF, setOf(StandardOpenOption.READ))
        channel.use { opened -> (opened as FileChannel).force(true) }
    }

    override fun close() {
        JdkFailures.attempted { stream.close() }
    }

    fun attributesOf(name: String): HostResult<NodeAttributes> = JdkFailures.attempted {
        val view = stream.getFileAttributeView(Path.of(name), PosixFileAttributeView::class.java, NOFOLLOW)
        PosixAttributes.of(view.readAttributes())
    }

    fun directoryOf(name: String): HostResult<DirectoryNode> = JdkFailures.attempted {
        val child = stream.newDirectoryStream(Path.of(name), NOFOLLOW) as SecureDirectoryStream<Path>
        JdkDirectory(child, path.resolve(name), isRoot = false)
    }

    fun fileOf(name: String, mode: OpenMode, isOwnerOnly: Boolean): HostResult<FileNode> = JdkFailures.attempted {
        val permissions = PosixAttributes.attributeOf(HostPermission.file(isOwnerOnly))
        val channel = stream.newByteChannel(Path.of(name), optionsOf(mode), permissions)
        JdkFile(channel as FileChannel)
    }

    fun deleted(name: String, kind: NodeKind): HostResult<Unit> = JdkFailures.attempted {
        if (kind == NodeKind.Directory) stream.deleteDirectory(Path.of(name))
        if (kind != NodeKind.Directory) stream.deleteFile(Path.of(name))
    }

    fun moved(name: String, target: JdkDirectory, targetName: String): HostResult<Unit> =
        JdkFailures.attempted { stream.move(Path.of(name), target.stream, Path.of(targetName)) }

    fun permitted(name: String, permissions: Set<HostPermission>): HostResult<Unit> = JdkFailures.attempted {
        val view = stream.getFileAttributeView(Path.of(name), PosixFileAttributeView::class.java, NOFOLLOW)
        view.setPermissions(PosixAttributes.posixOf(permissions))
    }

    private fun bounded(names: List<String>, limit: Int): HostResult<List<String>> {
        if (names.size > limit) return HostFailure.TooLarge.failed()
        return HostResult.Ok(names)
    }

    private fun namesUpTo(count: Int): List<String> = stream.newDirectoryStream(SELF, NOFOLLOW).use { listing ->
        val names = ArrayList<String>()
        val entries = listing.iterator()
        while (names.size < count && entries.hasNext()) names.add(entries.next().fileName.toString())
        names
    }

    private fun optionsOf(mode: OpenMode): Set<OpenOption> = buildSet {
        add(StandardOpenOption.READ.takeUnless { mode.isAppending } ?: StandardOpenOption.APPEND)
        add(NOFOLLOW)
        if (mode.isWriting) add(StandardOpenOption.WRITE)
        if (mode.isCreating && mode.isExclusive) add(StandardOpenOption.CREATE_NEW)
        if (mode.isCreating && !mode.isExclusive) add(StandardOpenOption.CREATE)
    }

    private companion object {
        val SELF: Path = Path.of(".")
        val NOFOLLOW: LinkOption = LinkOption.NOFOLLOW_LINKS
    }
}
