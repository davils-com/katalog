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

import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.Inspections
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.orNullIfMissing
import com.davils.katalog.files.internal.disk.then
import kotlin.time.Instant

/**
 * Tells whether the entry exists; a [DiskFile] and a [DiskDirectory] follow a symbolic link at the last name, so that
 * a broken link does not exist for them, while a [DiskLink] asks about the link itself.
 *
 * Like every check, the answer may be stale as soon as it returns: code that creates an entry when it is missing uses
 * `writeIfAbsent`, `ensureExists` or `ifExists(Existing.Fail)` instead of checking first.
 *
 * @return whether the entry exists.
 * @throws FileException if a directory on the way cannot be read, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.exists(): Boolean =
    spot.run(FileOperation.Inspect) { Inspections.exists(spot, isFollowingReads) }

/**
 * Reads what is known about the entry at once: its type, size, times, owner, permissions, key and attributes.
 *
 * @return the information.
 * @throws FileException if the entry is missing, with [FileError.NotFound], or cannot be read, with
 * [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.info(): FileInfo =
    FileInfo(spot.run(FileOperation.Inspect) { Inspections.attributes(spot, isFollowingReads) })

/**
 * Reads what is known about the entry, or returns `null` when it is missing.
 *
 * @return the information, or `null`.
 * @throws FileException if the entry cannot be read for another reason, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.infoOrNull(): FileInfo? {
    val found = spot.run(FileOperation.Inspect) { Inspections.attributes(spot, isFollowingReads).orNullIfMissing() }
    return found?.let(::FileInfo)
}

/**
 * Tells what the running program may do with the entry, as the operating system decides with its permissions and
 * access lists; a missing entry may do nothing.
 *
 * @return the access.
 * @throws FileException if a directory on the way cannot be read, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.access(): Access = spot.run(FileOperation.Inspect) {
    Inspections.access(spot, AccessMode.Read).then { isReadable ->
        Inspections.access(spot, AccessMode.Write).then { isWritable ->
            Inspections.access(spot, AccessMode.Execute).map { isExecutable ->
                Access(isReadable = isReadable, isWritable = isWritable, isExecutable = isExecutable)
            }
        }
    }
}

/**
 * Returns when the content of the entry was last changed.
 *
 * @return the time.
 * @throws FileException if the entry is missing or cannot be read, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.lastModified(): Instant = info().lastModified

/**
 * Tells whether the entry is hidden: its name starts with a dot on POSIX, it carries [DosAttribute.Hidden] on
 * Windows.
 *
 * @return whether it is hidden.
 * @throws FileException if the attributes cannot be read on Windows, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.isHidden(): Boolean = spot.run(FileOperation.Inspect) { Inspections.isHidden(spot) }

/**
 * Tells whether this entry and [other] are the same file of the disk, by its [FileKey], the counterpart of
 * `Files.isSameFile`.
 *
 * @param other the other entry.
 * @return whether both name the same file; `false` where the backend tells no keys.
 * @throws FileException if either entry is missing or cannot be read, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.isSameAs(other: Entry): Boolean = spot.run(FileOperation.Inspect) {
    Inspections.isSame(first = spot, second = other.spot, isFollowing = isFollowingReads)
}

/**
 * Returns the real path of the entry: absolute, with every link on the way resolved, the counterpart of
 * `toRealPath` and of `File.getCanonicalPath`.
 *
 * @return the real path.
 * @throws FileException if the entry is missing or cannot be resolved, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun Entry.realPath(): FilePath = spot.run(FileOperation.Inspect) { Inspections.realPath(spot) }

/**
 * Returns the absolute path of the entry, resolving a relative path against the current directory of the process,
 * the counterpart of `toAbsolutePath`.
 *
 * @return the absolute path.
 * @throws FileException if the current directory cannot be read, with [FileOperation.Locate].
 * @since 2.0.0
 */
public suspend fun Entry.absolute(): FilePath = spot.run(FileOperation.Locate) { spot.absolute() }
