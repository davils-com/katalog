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
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding

private const val SELF: String = "."
private const val KEEP: Int = -1
private const val DEFAULT_FILE_MODE: Int = 0x1B6
private const val DEFAULT_DIRECTORY_MODE: Int = 0x1FF

@DavilsPlatformBinding
internal class PosixDirectory(private val api: PosixApi, val descriptor: Int) : DirectoryHandle {
    private val entries: PosixEntries get() = api.entries

    override fun attributes(): Raw<FileAttributes> = attributes(SELF, isFollowingLinks = true)

    override fun attributes(name: String, isFollowingLinks: Boolean): Raw<FileAttributes> =
        entries.statAt(descriptor, name, isFollowingLinks).map { stat -> PosixAttributes.of(stat, api.system) }

    override fun openDirectory(name: String, isFollowingLinks: Boolean): Raw<DirectoryHandle> {
        val descriptorAt = entries.openDirectoryAt(descriptor, name, isFollowingLinks)
        val opened = descriptorAt.map { found -> PosixDirectory(api, found) }
        return LinkRefusal.classified(opened = opened, parent = this, name = name, isFollowingLinks = isFollowingLinks)
    }

    override fun openFile(name: String, request: OpenRequest): Raw<FileHandle> {
        val mode = request.permissions?.let(PosixPermission::modeOf) ?: DEFAULT_FILE_MODE
        val opened = entries.openFileAt(directory = descriptor, name = name, request = request, mode = mode)
        return opened.then { file -> exactMode(file, request, mode) }.map { file -> PosixFile(api, file) }
    }

    override fun readSymbolicLink(name: String): Raw<String> = entries.readLinkAt(descriptor, name)

    override fun names(limit: Int): Raw<List<String>> = entries.names(descriptor, limit)

    override fun access(name: String, mode: AccessMode): Raw<Boolean> = entries.accessAt(descriptor, name, mode)

    override fun setPermissions(name: String, permissions: Set<PosixPermission>, isFollowingLinks: Boolean): Raw<Unit> =
        entries.changeModeAt(
            directory = descriptor,
            name = name,
            mode = PosixPermission.modeOf(permissions),
            isFollowingLinks = isFollowingLinks,
        )

    override fun setTimes(name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        entries.setTimesAt(directory = descriptor, name = name, change = change, isFollowingLinks = isFollowingLinks)

    override fun setOwner(name: String, owner: String?, group: String?, isFollowingLinks: Boolean): Raw<Unit> {
        val user = owner?.let(api.system::userId) ?: Raw.Ok(KEEP)
        return user.then { userId ->
            val groupId = group?.let(api.system::groupId) ?: Raw.Ok(KEEP)
            groupId.then { found ->
                entries.changeOwnerAt(
                    directory = descriptor,
                    name = name,
                    user = userId,
                    group = found,
                    isFollowingLinks = isFollowingLinks,
                )
            }
        }
    }

    override fun setDosAttribute(
        name: String,
        attribute: DosAttribute,
        isEnabled: Boolean,
        isFollowingLinks: Boolean,
    ): Raw<Unit> = FileError.Unsupported.failed()

    override fun sync(): Raw<Unit> = api.io.sync(descriptor, isMetadata = true)

    override fun close() {
        api.io.close(descriptor)
    }

    override fun createDirectory(name: String, permissions: Set<PosixPermission>?): Raw<Unit> {
        val mode = permissions?.let(PosixPermission::modeOf) ?: DEFAULT_DIRECTORY_MODE
        val created = entries.makeDirectoryAt(descriptor, name, mode)
        if (permissions == null) return created
        return created.then {
            entries.changeModeAt(directory = descriptor, name = name, mode = mode, isFollowingLinks = false)
        }
    }

    override fun createSymbolicLink(name: String, target: String): Raw<Unit> = entries.symbolicLinkAt(
        target,
        descriptor,
        name,
    )

    override fun createLink(name: String, source: DirectoryHandle, sourceName: String): Raw<Unit> = entries.linkAt(
        sourceDirectory = (source as PosixDirectory).descriptor,
        sourceName = sourceName,
        directory = descriptor,
        name = name,
    )

    override fun delete(name: String, isDirectory: Boolean): Raw<Unit> = entries.unlinkAt(descriptor, name, isDirectory)

    override fun rename(name: String, target: DirectoryHandle, targetName: String, isReplacing: Boolean): Raw<Unit> =
        PosixRenames(entries).renamed(
            directory = descriptor,
            name = name,
            targetDirectory = (target as PosixDirectory).descriptor,
            targetName = targetName,
            isReplacing = isReplacing,
        )

    private fun exactMode(file: Int, request: OpenRequest, mode: Int): Raw<Int> {
        val isExplicit = request.isExclusive && request.permissions != null
        if (!isExplicit) return Raw.Ok(file)
        val changed = api.io.changeMode(file, mode)
        if (changed is Raw.Failed) api.io.close(file)
        return changed.map { file }
    }
}
