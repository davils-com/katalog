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

import com.davils.katalog.files.internal.disk.Inspections
import com.davils.katalog.files.internal.disk.TimesChange
import kotlin.time.Instant

/**
 * Deletes the entry: a file, a link or an empty directory, never what a link points to.
 *
 * @throws FileException if it is missing, with [FileError.NotFound], a directory that is not empty, with
 * [FileError.NotEmpty], or the deletion fails, all with [FileOperation.Delete].
 * @since 2.0.0
 */
public suspend fun Entry.delete() {
    spot.run(FileOperation.Delete) { Inspections.deleted(spot) }
}

/**
 * Deletes the entry if it exists: a file, a link or an empty directory.
 *
 * @return whether an entry was deleted.
 * @throws FileException if a directory is not empty, with [FileError.NotEmpty], or the deletion fails, with
 * [FileOperation.Delete].
 * @since 2.0.0
 */
public suspend fun Entry.deleteIfExists(): Boolean =
    spot.run(FileOperation.Delete) { Inspections.deletedIfExists(spot) }

/**
 * Sets the POSIX permissions of the entry: `setPermissions(permissions("rw-r-----"))`.
 *
 * The change never follows a symbolic link; Linux and macOS refuse permissions on a link itself.
 *
 * @param permissions the permissions.
 * @throws FileException if the entry is missing, the platform has no POSIX permissions, with
 * [FileError.Unsupported], or the change is refused, all with [FileOperation.Change].
 * @since 2.0.0
 */
public suspend fun Entry.setPermissions(permissions: Permissions) {
    spot.run(FileOperation.Change) {
        spot.located { parent, name -> parent.setPermissions(name, permissions.posix, isFollowingLinks = false) }
    }
}

/**
 * Sets the POSIX permissions of the entry right by right: `permissions { owner(read, write); group(read) }`.
 *
 * @param block grants the rights; what it does not grant is denied.
 * @throws FileException if the entry is missing, the platform has no POSIX permissions, with
 * [FileError.Unsupported], or the change is refused, all with [FileOperation.Change].
 * @since 2.0.0
 */
public suspend fun Entry.permissions(block: PermissionsBuilder.() -> Unit) {
    setPermissions(
        com.davils.katalog.files
            .permissions(block),
    )
}

/**
 * Makes the entry read-only or writable again, on every platform: on POSIX it takes the write permissions away from
 * everyone or gives it back to the owner, on Windows it sets or clears [DosAttribute.ReadOnly].
 *
 * @param readOnly whether the entry becomes read-only.
 * @throws FileException if the entry is missing or the change is refused, with [FileOperation.Change].
 * @since 2.0.0
 */
public suspend fun Entry.setReadOnly(readOnly: Boolean) {
    spot.run(FileOperation.Change) { Inspections.readOnly(spot, readOnly) }
}

/**
 * Sets when the content of the entry was last changed.
 *
 * @param time the time.
 * @throws FileException if the entry is missing or the change is refused, with [FileOperation.Change].
 * @since 2.0.0
 */
public suspend fun Entry.setLastModified(time: Instant) {
    val change = TimesChange(lastModified = time, lastAccess = null, creation = null)
    spot.run(FileOperation.Change) {
        spot.located { parent, name -> parent.setTimes(name, change, isFollowingLinks = false) }
    }
}

/**
 * Sets when the content of the entry was last read.
 *
 * @param time the time.
 * @throws FileException if the entry is missing or the change is refused, with [FileOperation.Change].
 * @since 2.0.0
 */
public suspend fun Entry.setLastAccess(time: Instant) {
    val change = TimesChange(lastModified = null, lastAccess = time, creation = null)
    spot.run(FileOperation.Change) {
        spot.located { parent, name -> parent.setTimes(name, change, isFollowingLinks = false) }
    }
}

/**
 * Sets the owner and, if given, the group of the entry on POSIX, the counterpart of `chown`.
 *
 * On Windows, where [FileInfo.owner] is the SID of the owner, the native library and `mingwX64` accept only the owner
 * the entry has, without a group, and refuse every change with [FileError.Unsupported].
 *
 * @param owner the name of the new owner.
 * @param group the name of the new group, or `null` to keep it.
 * @throws FileException if the entry is missing, a name is unknown, the platform has no owners, with
 * [FileError.Unsupported], or the change is refused, usually with [FileError.AccessDenied], all with
 * [FileOperation.Change].
 * @since 2.0.0
 */
public suspend fun Entry.setOwner(owner: String, group: String? = null) {
    spot.run(FileOperation.Change) {
        spot.located { parent, name ->
            parent.setOwner(name = name, owner = owner, group = group, isFollowingLinks = false)
        }
    }
}

/**
 * Sets or clears an attribute of Windows on the entry.
 *
 * @param attribute the attribute.
 * @param enabled whether it is set.
 * @throws FileException if the entry is missing, the platform has no such attributes, with [FileError.Unsupported],
 * or the change is refused, all with [FileOperation.Change].
 * @since 2.0.0
 */
public suspend fun Entry.setDosAttribute(attribute: DosAttribute, enabled: Boolean) {
    spot.run(FileOperation.Change) {
        spot.located { parent, name ->
            parent.setDosAttribute(name = name, attribute = attribute, isEnabled = enabled, isFollowingLinks = false)
        }
    }
}
