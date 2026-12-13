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

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.PosixPermission

internal class FakeDirectory(
    private val found: Raw<FileAttributes> = FileError.NotFound.failed(),
    private val link: Raw<String> = FileError.NotLink.failed(),
    private val opened: Raw<DirectoryHandle>? = null,
    private val permitted: Raw<Unit> = FileError.Unsupported.failed(),
) : DirectoryHandle {
    val dosChanges: MutableList<Pair<DosAttribute, Boolean>> = ArrayList()
    val permissionChanges: MutableList<Set<PosixPermission>> = ArrayList()

    override fun attributes(): Raw<FileAttributes> = found

    override fun attributes(name: String, isFollowingLinks: Boolean): Raw<FileAttributes> = found

    override fun openDirectory(name: String, isFollowingLinks: Boolean): Raw<DirectoryHandle> = opened ?: Raw.Ok(this)

    override fun openFile(name: String, request: OpenRequest): Raw<FileHandle> = FileError.Unsupported.failed()

    override fun readSymbolicLink(name: String): Raw<String> = link

    override fun names(limit: Int): Raw<List<String>> = Raw.Ok(emptyList())

    override fun access(name: String, mode: AccessMode): Raw<Boolean> = Raw.Ok(false)

    override fun setPermissions(name: String, permissions: Set<PosixPermission>, isFollowingLinks: Boolean): Raw<Unit> {
        permissionChanges.add(permissions)
        return permitted
    }

    override fun setTimes(name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        FileError.Unsupported.failed()

    override fun setOwner(name: String, owner: String?, group: String?, isFollowingLinks: Boolean): Raw<Unit> =
        FileError.Unsupported.failed()

    override fun setDosAttribute(
        name: String,
        attribute: DosAttribute,
        isEnabled: Boolean,
        isFollowingLinks: Boolean,
    ): Raw<Unit> {
        dosChanges.add(attribute to isEnabled)
        return done
    }

    override fun sync(): Raw<Unit> = done

    override fun close() = Unit

    override fun createDirectory(name: String, permissions: Set<PosixPermission>?): Raw<Unit> =
        FileError.Unsupported.failed()

    override fun createSymbolicLink(name: String, target: String): Raw<Unit> = FileError.Unsupported.failed()

    override fun createLink(name: String, source: DirectoryHandle, sourceName: String): Raw<Unit> =
        FileError.Unsupported.failed()

    override fun delete(name: String, isDirectory: Boolean): Raw<Unit> = FileError.Unsupported.failed()

    override fun rename(name: String, target: DirectoryHandle, targetName: String, isReplacing: Boolean): Raw<Unit> =
        FileError.Unsupported.failed()
}
