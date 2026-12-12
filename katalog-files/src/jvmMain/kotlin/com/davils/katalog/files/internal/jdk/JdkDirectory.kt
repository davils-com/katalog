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

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.LinkRefusal
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.PosixFileAttributeView

@DavilsPlatformBinding
internal class JdkDirectory(private val stream: SecureDirectoryStream<Path>?, val path: Path) : DirectoryHandle {
    private val views = JdkViews(path)

    override fun attributes(): Raw<FileAttributes> = JdkFailures.attempted {
        val view = stream?.getFileAttributeView(PosixFileAttributeView::class.java)
        JdkAttributes.of(view?.readAttributes() ?: views.read(path, isFollowingLinks = true))
    }

    override fun attributes(name: String, isFollowingLinks: Boolean): Raw<FileAttributes> = JdkFailures.attempted {
        val options = JdkViews.linkOptions(isFollowingLinks)
        val view = stream?.getFileAttributeView(Path.of(name), PosixFileAttributeView::class.java, *options)
        JdkAttributes.of(view?.readAttributes() ?: views.read(pathOf(name), isFollowingLinks))
    }

    override fun openDirectory(name: String, isFollowingLinks: Boolean): Raw<DirectoryHandle> {
        val secure = stream ?: return pathDirectory(name, isFollowingLinks)
        val opened = JdkFailures.attempted {
            val options = JdkViews.linkOptions(isFollowingLinks)
            val child = secure.newDirectoryStream(Path.of(name), *options) as SecureDirectoryStream<Path>
            JdkDirectory(child, pathOf(name))
        }
        return LinkRefusal.classified(opened = opened, parent = this, name = name, isFollowingLinks = isFollowingLinks)
    }

    override fun openFile(name: String, request: OpenRequest): Raw<FileHandle> = LinkRefusal.classified(
        opened = openedFile(name, request),
        parent = this,
        name = name,
        isFollowingLinks = request.isFollowingLinks,
    )

    private fun openedFile(name: String, request: OpenRequest): Raw<FileHandle> = JdkFailures.attempted {
        val options = JdkViews.openOptions(request)
        val created = JdkAttributes.attributeOf(request.permissions.takeIf { request.isCreating && views.isPosix })
        val channel = stream?.newByteChannel(Path.of(name), options, *created)
            ?: FileChannel.open(pathOf(name), options, *created)
        val target = pathOf(name)
        JdkFile(channel as FileChannel) {
            JdkFailures.attempted { JdkAttributes.of(views.read(target, request.isFollowingLinks)) }
        }
    }

    override fun readSymbolicLink(name: String): Raw<String> = JdkFailures.attempted {
        Files.readSymbolicLink(pathOf(name)).toString()
    }

    override fun names(limit: Int): Raw<List<String>> = JdkFailures.attemptedRaw {
        val listing = stream?.newDirectoryStream(SELF, *JdkViews.NOFOLLOW) ?: Files.newDirectoryStream(path)
        val names = listing.use { entries -> JdkViews.namesUpTo(entries.iterator(), limit + 1) }
        Raw.Ok(names).takeIf { names.size <= limit } ?: FileError.LimitExceeded.failed()
    }

    override fun access(name: String, mode: AccessMode): Raw<Boolean> = JdkFailures.attempted {
        val target = pathOf(name)
        when (mode) {
            AccessMode.Read -> Files.isReadable(target)
            AccessMode.Write -> Files.isWritable(target)
            AccessMode.Execute -> Files.isExecutable(target)
        }
    }

    override fun setPermissions(name: String, permissions: Set<PosixPermission>, isFollowingLinks: Boolean): Raw<Unit> {
        if (!views.isPosix) return FileError.Unsupported.failed()
        return JdkFailures.attempted {
            posixView(name, isFollowingLinks).setPermissions(JdkAttributes.nioOf(permissions))
        }
    }

    override fun setTimes(name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> = JdkFailures
        .attempted {
            val options = JdkViews.linkOptions(isFollowingLinks)
            val view = stream?.getFileAttributeView(Path.of(name), BasicFileAttributeView::class.java, *options)
                ?: Files.getFileAttributeView(pathOf(name), BasicFileAttributeView::class.java, *options)
            view.setTimes(
                JdkAttributes.timeOf(change.lastModified),
                JdkAttributes.timeOf(change.lastAccess),
                JdkAttributes.timeOf(change.creation),
            )
        }

    override fun setOwner(name: String, owner: String?, group: String?, isFollowingLinks: Boolean): Raw<Unit> {
        val isGroupUnsupported = group != null && !views.isPosix
        if (isGroupUnsupported) return FileError.Unsupported.failed()
        return views.owned(target = pathOf(name), owner = owner, group = group, isFollowingLinks = isFollowingLinks)
    }

    override fun setDosAttribute(
        name: String,
        attribute: DosAttribute,
        isEnabled: Boolean,
        isFollowingLinks: Boolean,
    ): Raw<Unit> {
        if (views.isPosix) return FileError.Unsupported.failed()
        return JdkFailures.attempted {
            val key = JdkAttributes.dosNames.getValue(attribute)
            Files.setAttribute(pathOf(name), key, isEnabled, *JdkViews.linkOptions(isFollowingLinks))
        }
    }

    override fun sync(): Raw<Unit> {
        val secure = stream ?: return FileError.Unsupported.failed()
        return JdkFailures.attempted {
            val channel = secure.newByteChannel(SELF, setOf(StandardOpenOption.READ))
            channel.use { opened -> (opened as FileChannel).force(true) }
        }
    }

    override fun close() {
        JdkFailures.attempted { stream?.close() }
    }

    override fun createDirectory(name: String, permissions: Set<PosixPermission>?): Raw<Unit> {
        val created = JdkFailures.attempted {
            val attributes = JdkAttributes.attributeOf(permissions.takeIf { views.isPosix })
            Files.createDirectory(pathOf(name), *attributes)
        }
        return created.then { done }
    }

    override fun createSymbolicLink(name: String, target: String): Raw<Unit> {
        val created = JdkFailures.attempted { Files.createSymbolicLink(pathOf(name), Path.of(target)) }
        return created.then { done }
    }

    override fun createLink(name: String, source: DirectoryHandle, sourceName: String): Raw<Unit> {
        val created = JdkFailures.attempted {
            Files.createLink(pathOf(name), (source as JdkDirectory).pathOf(sourceName))
        }
        return created.then { done }
    }

    override fun delete(name: String, isDirectory: Boolean): Raw<Unit> =
        JdkFailures.attempted { deleted(name, isDirectory) }

    override fun rename(name: String, target: DirectoryHandle, targetName: String, isReplacing: Boolean): Raw<Unit> {
        val destination = target as JdkDirectory
        val existing = destination.attributes(targetName, isFollowingLinks = false)
        val isOccupied = !isReplacing && existing is Raw.Ok
        if (isOccupied) return FileError.AlreadyExists.failed()
        return JdkFailures.attempted { moved(name, destination, targetName) }
    }

    fun pathOf(name: String): Path = path.resolve(name)

    private fun moved(name: String, destination: JdkDirectory, targetName: String) {
        val secure = stream
        val targetStream = destination.stream
        if (secure != null && targetStream != null) {
            secure.move(Path.of(name), targetStream, Path.of(targetName))
            return
        }
        Files.move(pathOf(name), destination.pathOf(targetName), *JdkViews.REPLACING_MOVE)
    }

    private fun deleted(name: String, isDirectory: Boolean) {
        val secure = stream
        if (secure == null) {
            Files.delete(pathOf(name))
            return
        }
        when (isDirectory) {
            true -> secure.deleteDirectory(Path.of(name))
            false -> secure.deleteFile(Path.of(name))
        }
    }

    private fun posixView(name: String, isFollowingLinks: Boolean): PosixFileAttributeView {
        val options = JdkViews.linkOptions(isFollowingLinks)
        return stream?.getFileAttributeView(Path.of(name), PosixFileAttributeView::class.java, *options)
            ?: Files.getFileAttributeView(pathOf(name), PosixFileAttributeView::class.java, *options)
    }

    private fun pathDirectory(name: String, isFollowingLinks: Boolean): Raw<DirectoryHandle> =
        attributes(name, isFollowingLinks).then { found ->
            val error =
                FileError.LinkLoop.takeIf { found.isSymbolicLink }
                    ?: FileError.NotDirectory.takeUnless { found.isDirectory }
            error?.failed() ?: Raw.Ok(JdkDirectory(stream = null, path = pathOf(name)))
        }

    private companion object {
        val SELF: Path = Path.of(".")
    }
}
