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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileType
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.LinkRefusal
import com.davils.katalog.files.internal.disk.OnceRelease
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.ReparsePoints
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.katalog.files.internal.path.PathRoot

private const val KEEP: Long = 0
private const val KEEP_ATTRIBUTES: Int = 0
private val keptTimes: NtTimes = NtTimes(creation = KEEP, lastAccess = KEEP, lastWrite = KEEP)

internal class NtDirectory(private val calls: NtCalls, private val handle: Long) : DirectoryHandle {
    private val api: NtApi = calls.api
    private val release = OnceRelease()

    override fun attributes(): Raw<FileAttributes> = live().then { NtQueries.attributes(api, handle) }

    override fun attributes(name: String, isFollowingLinks: Boolean): Raw<FileAttributes> {
        val entry = NtNames.entry(name)
        val owned = opened(entry, NtRequests.ownedAttributes(isFollowingLinks))
        if (owned.errorOrNull() != FileError.AccessDenied) {
            return owned.then { opened ->
                try {
                    NtQueries.ownedAttributes(api, opened)
                } finally {
                    api.close(opened)
                }
            }
        }
        return withEntry(entry, NtRequests.attributes(isFollowingLinks)) { opened -> NtQueries.attributes(api, opened) }
    }

    override fun openDirectory(name: String, isFollowingLinks: Boolean): Raw<DirectoryHandle> {
        val opened = opened(NtNames.entry(name), NtRequests.directory(isFollowingLinks))
        val vetted = opened.then { entry ->
            calls.vetted(
                entry,
            ) { stat -> NtRefusals.directory(stat, isFollowingLinks) }
        }
        val directory = vetted.map { entry -> NtDirectory(calls, entry) }
        return LinkRefusal.classified(
            opened = directory,
            parent = this,
            name = name,
            isFollowingLinks = isFollowingLinks,
        )
    }

    override fun openFile(name: String, request: OpenRequest): Raw<FileHandle> {
        val isOwnerOnly = request.isCreating && request.permissions != null
        val isFollowingLinks = request.isFollowingLinks
        val opened = opened(NtNames.entry(name), NtRequests.file(request), isOwnerOnly)
        val vetted = opened.then { entry -> calls.vetted(entry) { stat -> NtRefusals.file(stat, isFollowingLinks) } }
        val truncated = vetted.then { entry -> calls.truncated(entry, request.isTruncating) }
        val classified = LinkRefusal.classified(
            opened = truncated,
            parent = this,
            name = name,
            isFollowingLinks = isFollowingLinks,
        )
        return directoryRecovered(classified, name).map { entry -> NtFile(api, entry, isWritable = request.isWriting) }
    }

    override fun readSymbolicLink(name: String): Raw<String> =
        withEntry(NtNames.entry(name), NtRequests.attributes(isFollowingLinks = false)) { entry ->
            val bytes = ByteArray(NtConstants.REPARSE_SIZE)
            val read = NtErrors.decoded(api.readReparse(entry, bytes))
            read.then { length -> ReparsePoints.target(bytes, minOf(a = length, b = bytes.size + 1L).toInt()) }
        }

    override fun names(limit: Int): Raw<List<String>> = live().then { NtListing.names(api, handle, limit) }

    override fun access(name: String, mode: AccessMode): Raw<Boolean> {
        val found = withEntry(NtNames.entry(name), NtRequests.attributes(isFollowingLinks = true)) { entry ->
            NtQueries.stat(api, entry)
        }
        return found.then { stat ->
            val isReadOnly = mode == AccessMode.Write && stat.isReadOnly && stat.type != FileType.Directory
            Raw.Ok(false).takeIf { isReadOnly } ?: probed(name, mode)
        }
    }

    override fun setPermissions(name: String, permissions: Set<PosixPermission>, isFollowingLinks: Boolean): Raw<Unit> =
        live().then { FileError.Unsupported.failed() }

    override fun setTimes(name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> {
        val times = live().then {
            NtTicks.timesOf(change)?.let { found -> Raw.Ok(found) } ?: FileError.Unsupported.failed()
        }
        return times.then { found ->
            withEntry(NtNames.entry(name), NtRequests.writableAttributes(isFollowingLinks)) { entry ->
                NtErrors.unit(api.setBasic(entry, found, KEEP_ATTRIBUTES))
            }
        }
    }

    override fun setOwner(name: String, owner: String?, group: String?, isFollowingLinks: Boolean): Raw<Unit> {
        val found = attributes(name, isFollowingLinks)
        return found.then { current ->
            val isKept = (owner == null || owner == current.owner) && group == null
            done.takeIf { isKept } ?: FileError.Unsupported.failed()
        }
    }

    override fun setDosAttribute(
        name: String,
        attribute: DosAttribute,
        isEnabled: Boolean,
        isFollowingLinks: Boolean,
    ): Raw<Unit> = withEntry(NtNames.entry(name), NtRequests.writableAttributes(isFollowingLinks)) { entry ->
        NtQueries.stat(api, entry).then { stat ->
            NtErrors.unit(api.setBasic(entry, keptTimes, stat.attributesChanged(attribute, isEnabled)))
        }
    }

    override fun sync(): Raw<Unit> = live().then { FileError.Unsupported.failed() }

    override fun close() {
        if (release.claim()) api.close(handle)
    }

    override fun createDirectory(name: String, permissions: Set<PosixPermission>?): Raw<Unit> {
        val created = opened(NtNames.created(name), NtRequests.newDirectory, isOwnerOnly = permissions != null)
        return created.then { entry ->
            api.close(entry)
            done
        }
    }

    override fun createSymbolicLink(name: String, target: String): Raw<Unit> {
        val path = FilePath.parseOrNull(
            target,
            PathStyle.Windows,
        ) ?: return live().then { FileError.InvalidPath.failed() }
        val record = live().then { NtLinkRecord.of(path) }
        return record.then { bytes ->
            val created = opened(NtNames.created(name), NtRequests.newLink(isDirectory = isDirectoryTarget(path)))
            created.then { entry -> calls.linked(entry, bytes) }
        }
    }

    override fun createLink(name: String, source: DirectoryHandle, sourceName: String): Raw<Unit> {
        val origin = source as? NtDirectory ?: return FileError.CrossDevice.failed()
        val created = live().then { NtNames.created(name) }
        return created.then { linkName ->
            origin.withEntry(NtNames.changed(sourceName), NtRequests.linkSource) { entry ->
                NtErrors.unit(api.link(handle = entry, targetParent = handle, name = linkName))
            }
        }
    }

    override fun delete(name: String, isDirectory: Boolean): Raw<Unit> =
        withEntry(NtNames.changed(name), NtRequests.removal) { entry ->
            NtQueries.stat(api, entry).then { stat ->
                NtRefusals.removal(stat, isDirectory)?.failed() ?: NtErrors.unit(api.dispose(entry))
            }
        }

    override fun rename(name: String, target: DirectoryHandle, targetName: String, isReplacing: Boolean): Raw<Unit> {
        val destination = (target as? NtDirectory)?.liveHandle() ?: FileError.CrossDevice.failed()
        val moved = NtNames.changed(targetName)
        val prepared = destination.then { parent -> moved.map { checked -> parent to checked } }
        return prepared.then { [parent, checked] ->
            withEntry(NtNames.changed(name), NtRequests.removal) { entry ->
                val result = api.rename(
                    handle = entry,
                    targetParent = parent,
                    name = checked,
                    isReplacing = isReplacing,
                )
                NtErrors.unit(result)
            }
        }
    }

    private fun liveHandle(): Raw<Long> = live().map { handle }

    private fun live(): Raw<Unit> = FileError.Closed.failed().takeIf { release.isReleased } ?: done

    private fun opened(name: Raw<String>, request: NtRequest, isOwnerOnly: Boolean = false): Raw<Long> {
        val isDirectory = request.options and NtConstants.FILE_DIRECTORY_FILE != 0
        val checked = live().then { name }
        return checked.then { entryName ->
            calls.descriptor(isOwnerOnly, isDirectory).then { security ->
                calls.opened(parent = handle, name = entryName, request = request, descriptor = security)
            }
        }
    }

    private inline fun <T> withEntry(name: Raw<String>, request: NtRequest, action: (Long) -> Raw<T>): Raw<T> =
        opened(name, request).then { entry ->
            try {
                action(entry)
            } finally {
                api.close(entry)
            }
        }

    private fun probed(name: String, mode: AccessMode): Raw<Boolean> {
        val opened = opened(NtNames.entry(name), NtRequests.probe(mode))
        val isDenied = opened.errorOrNull() == FileError.AccessDenied
        return Raw.Ok(false).takeIf { isDenied } ?: opened.map { entry ->
            api.close(entry)
            true
        }
    }

    private fun directoryRecovered(opened: Raw<Long>, name: String): Raw<Long> {
        val isDenied = opened.errorOrNull() == FileError.AccessDenied
        val isDirectory = isDenied && attributes(name, isFollowingLinks = true).valueOrNull()?.isDirectory == true
        return FileError.IsDirectory.failed().takeIf { isDirectory } ?: opened
    }

    private fun isDirectoryTarget(target: FilePath): Boolean {
        val isRemote = target.isAbsolute && target.root !is PathRoot.Drive
        if (isRemote) return false
        val disk = NtDisk(api)
        val located = Raw.Ok(target).takeIf { target.isAbsolute }
        val absolute = located ?: disk.pathOf(handle).map { own -> own.resolve(target).normalized() }
        return absolute.valueOrNull()?.let(disk::isDirectory) == true
    }
}
