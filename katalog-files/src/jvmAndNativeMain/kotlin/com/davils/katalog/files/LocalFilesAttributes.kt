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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import kotlin.time.Instant

/**
 * Sets the times of the entry at [path], the counterpart of `BasicFileAttributeView.setTimes`; a `null` time stays as
 * it is.
 *
 * @param path the path of the entry.
 * @param lastModified the new time of the last change.
 * @param lastAccess the new time of the last read.
 * @param creation the new time of the creation, which only Windows and macOS keep; elsewhere it is ignored.
 * @param isFollowingLinks whether a symbolic link at the last name is followed.
 * @return a success or the failure.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setTimes(
    path: FilePath,
    lastModified: Instant?,
    lastAccess: Instant? = null,
    creation: Instant? = null,
    isFollowingLinks: Boolean = true,
): FilesResult<Unit> {
    val change = TimesChange(lastModified = lastModified, lastAccess = lastAccess, creation = creation)
    return performed(path) { located(path) { parent, name -> parent.setTimes(name, change, isFollowingLinks) } }
}

/**
 * Sets the time of the last change of the entry at [path], the counterpart of `Files.setLastModifiedTime` and
 * `File.setLastModified`.
 *
 * @param path the path of the entry; a link is followed.
 * @param time the new time.
 * @return a success or the failure.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setLastModified(path: FilePath, time: Instant): FilesResult<Unit> =
    setTimes(path = path, lastModified = time)

/**
 * Sets the POSIX permissions of the entry at [path], the counterpart of `Files.setPosixFilePermissions`.
 *
 * @param path the path of the entry.
 * @param permissions the new permissions.
 * @param isFollowingLinks whether a symbolic link at the last name is followed; Linux cannot change the permissions
 * of a link itself and reports [FileError.Unsupported].
 * @return a success, or [FileError.Unsupported] on Windows.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setPermissions(
    path: FilePath,
    permissions: Set<PosixPermission>,
    isFollowingLinks: Boolean = true,
): FilesResult<Unit> = performed(path) {
    located(path) { parent, name -> parent.setPermissions(name, permissions, isFollowingLinks) }
}

/**
 * Sets the owner, the group or both of the entry at [path], the counterpart of `Files.setOwner` and
 * `PosixFileAttributeView.setGroup`; a `null` value stays as it is. Changing the owner usually needs the rights of an
 * administrator.
 *
 * @param path the path of the entry.
 * @param owner the name of the new owner.
 * @param group the name of the new group.
 * @param isFollowingLinks whether a symbolic link at the last name is followed.
 * @return a success, [FileError.NotFound] for an unknown user or group, or [FileError.Unsupported] on Windows.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setOwner(
    path: FilePath,
    owner: String?,
    group: String? = null,
    isFollowingLinks: Boolean = true,
): FilesResult<Unit> = performed(path) {
    located(path) { parent, name ->
        parent.setOwner(name = name, owner = owner, group = group, isFollowingLinks = isFollowingLinks)
    }
}

/**
 * Sets or clears an attribute of Windows on the entry at [path], the counterpart of the setters of
 * `DosFileAttributeView`.
 *
 * @param path the path of the entry.
 * @param attribute the attribute to change.
 * @param isEnabled whether it is set or cleared.
 * @return a success, or [FileError.Unsupported] on POSIX.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setDosAttribute(
    path: FilePath,
    attribute: DosAttribute,
    isEnabled: Boolean
): FilesResult<Unit> = performed(path) {
    located(path) { parent, name ->
        parent.setDosAttribute(name = name, attribute = attribute, isEnabled = isEnabled, isFollowingLinks = true)
    }
}

/**
 * Grants or withdraws reading the entry at [path], the counterpart of `File.setReadable`: on POSIX the read bit of
 * the owner, and of the group and the others as well unless [isOwnerOnly] is set.
 *
 * @param path the path of the entry; a link is followed.
 * @param isEnabled whether reading is granted.
 * @param isOwnerOnly whether only the bit of the owner changes.
 * @return a success, or [FileError.Unsupported] on Windows, where every file is readable to its owner.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setReadable(
    path: FilePath,
    isEnabled: Boolean,
    isOwnerOnly: Boolean = true
): FilesResult<Unit> {
    val bits = bitsOf(
        owner = PosixPermission.OwnerRead,
        group = PosixPermission.GroupRead,
        others = PosixPermission.OthersRead,
        isOwnerOnly = isOwnerOnly,
    )
    return changedBits(path, isEnabled, bits)
}

/**
 * Grants or withdraws writing the entry at [path], the counterpart of `File.setWritable`: on POSIX the write bits as
 * [setReadable] does with the read bits, on Windows by clearing or setting [DosAttribute.ReadOnly].
 *
 * @param path the path of the entry; a link is followed.
 * @param isEnabled whether writing is granted.
 * @param isOwnerOnly whether only the bit of the owner changes on POSIX.
 * @return a success or the failure.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setWritable(
    path: FilePath,
    isEnabled: Boolean,
    isOwnerOnly: Boolean = true
): FilesResult<Unit> {
    if (style == PathStyle.Windows) return setDosAttribute(path, DosAttribute.ReadOnly, isEnabled = !isEnabled)
    val bits = bitsOf(
        owner = PosixPermission.OwnerWrite,
        group = PosixPermission.GroupWrite,
        others = PosixPermission.OthersWrite,
        isOwnerOnly = isOwnerOnly,
    )
    return changedBits(path, isEnabled, bits)
}

/**
 * Grants or withdraws running the file or entering the directory at [path], the counterpart of `File.setExecutable`.
 *
 * @param path the path of the entry; a link is followed.
 * @param isEnabled whether running is granted.
 * @param isOwnerOnly whether only the bit of the owner changes.
 * @return a success, or [FileError.Unsupported] on Windows, where the extension decides what runs.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setExecutable(
    path: FilePath,
    isEnabled: Boolean,
    isOwnerOnly: Boolean = true
): FilesResult<Unit> {
    val bits = bitsOf(
        owner = PosixPermission.OwnerExecute,
        group = PosixPermission.GroupExecute,
        others = PosixPermission.OthersExecute,
        isOwnerOnly = isOwnerOnly,
    )
    return changedBits(path, isEnabled, bits)
}

/**
 * Makes the entry at [path] read-only for everyone, the counterpart of `File.setReadOnly`.
 *
 * @param path the path of the entry; a link is followed.
 * @return a success or the failure.
 * @since 2.0.0
 */
public suspend fun LocalFiles.setReadOnly(path: FilePath): FilesResult<Unit> =
    setWritable(path = path, isEnabled = false, isOwnerOnly = false)

private fun bitsOf(
    owner: PosixPermission,
    group: PosixPermission,
    others: PosixPermission,
    isOwnerOnly: Boolean,
): Set<PosixPermission> {
    if (isOwnerOnly) return setOf(owner)
    return setOf(owner, group, others)
}

private suspend fun LocalFiles.changedBits(
    path: FilePath,
    isEnabled: Boolean,
    bits: Set<PosixPermission>
): FilesResult<Unit> = performed(path) {
    located(path) { parent, name ->
        val found = parent.attributes(name, isFollowingLinks = true)
        val permissions = found.then { attributes -> changed(attributes, isEnabled, bits) }
        permissions.then { granted -> parent.setPermissions(name, granted, isFollowingLinks = true) }
    }
}

private fun changed(found: FileAttributes, isEnabled: Boolean, bits: Set<PosixPermission>): Raw<Set<PosixPermission>> {
    val current = found.permissions ?: return FileError.Unsupported.failed()
    val next = when (isEnabled) {
        true -> current + bits
        false -> current - bits
    }
    return Raw.Ok(next)
}
