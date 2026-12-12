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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.DirectoryCreation
import com.davils.katalog.files.internal.disk.Listing
import com.davils.katalog.files.internal.disk.Trees
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val LISTING_BATCH: Int = 256

/**
 * Creates the directory with every missing parent: `create()`, or `create { ownerOnly() }`.
 *
 * @param options declares the permissions of the directories created.
 * @throws FileException if an entry exists at the path already, with [FileError.AlreadyExists], an entry on the way
 * is no directory, with [FileError.NotDirectory], or the creation fails, all with [FileOperation.Create].
 * @since 2.0.0
 */
public suspend fun DiskDirectory.create(options: CreateOptions.() -> Unit = {}) {
    val declared = CreateOptions().apply(options)
    spot.run(FileOperation.Create) { DirectoryCreation.created(spot, declared.permissions) }
}

/**
 * Creates the directory with every missing parent unless it exists already, the counterpart of
 * `Files.createDirectories` and `File.mkdirs`; calling it again changes nothing.
 *
 * @param options declares the permissions of the directories created.
 * @throws FileException if an entry on the way or at the path is no directory, with [FileError.NotDirectory], or the
 * creation fails, all with [FileOperation.Create].
 * @since 2.0.0
 */
public suspend fun DiskDirectory.ensureExists(options: CreateOptions.() -> Unit = {}) {
    val declared = CreateOptions().apply(options)
    spot.run(FileOperation.Create) { DirectoryCreation.ensured(spot.locator, spot.target, declared.permissions) }
}

/**
 * Lists the entries of the directory, sorted by name, each typed without following a symbolic link: a link is a
 * [DiskLink].
 *
 * @return the entries.
 * @throws FileException if the directory is missing, has more than [DiskLimits.maxListEntries] entries, with
 * [FileError.LimitExceeded], or cannot be read, all with [FileOperation.List].
 * @since 2.0.0
 */
public suspend fun DiskDirectory.list(): List<Entry> {
    val names = spot.run(FileOperation.List) { Listing.names(spot) }
    return spot.run(FileOperation.List) { Listing.typed(spot, names) }.immutableList()
}

/**
 * Lists the regular files of the directory and its devices, sockets and pipes, sorted by name; links are left out.
 *
 * @return the files.
 * @throws FileException as [list] does.
 * @since 2.0.0
 */
public suspend fun DiskDirectory.files(): List<DiskFile> {
    val found = list().filterIsInstance<DiskFile>()
    return found.immutableList()
}

/**
 * Lists the directories in the directory, sorted by name; links to directories are left out.
 *
 * @return the directories.
 * @throws FileException as [list] does.
 * @since 2.0.0
 */
public suspend fun DiskDirectory.directories(): List<DiskDirectory> {
    val found = list().filterIsInstance<DiskDirectory>()
    return found.immutableList()
}

/**
 * Emits the entries of the directory one by one, sorted by name and typed as [list] types them, reading the type of
 * an entry only when it is emitted.
 *
 * @return the cold flow of entries.
 * @throws FileException when collected, as [list] does.
 * @since 2.0.0
 */
public fun DiskDirectory.entries(): Flow<Entry> = flow {
    val names = spot.run(FileOperation.List) { Listing.names(spot) }
    names.chunked(LISTING_BATCH).forEach { batch ->
        spot.run(FileOperation.List) { Listing.typed(spot, batch) }.forEach { entry -> emit(entry) }
    }
}

/**
 * Tells whether the directory has no entries.
 *
 * @return whether it is empty.
 * @throws FileException if the directory is missing or cannot be read, with [FileOperation.List].
 * @since 2.0.0
 */
public suspend fun DiskDirectory.isEmpty(): Boolean = spot.run(FileOperation.List) { Listing.isEmpty(spot) }

/**
 * Deletes everything in the directory and keeps the directory, never following a symbolic link.
 *
 * @return the number of entries deleted.
 * @throws FileException if the directory is missing, a limit of [DiskLimits] is reached or a deletion fails, with
 * [FileOperation.Delete]; what was deleted before the failure stays deleted.
 * @since 2.0.0
 */
public suspend fun DiskDirectory.clear(): Int = spot.run(FileOperation.Delete) { Trees.cleared(spot) }

/**
 * Deletes the directory with everything in it, never following a symbolic link, the counterpart of `rm -r`.
 *
 * @return the number of entries deleted, the directory included; `0` when it did not exist.
 * @throws FileException if a limit of [DiskLimits] is reached or a deletion fails, with [FileOperation.Delete]; what
 * was deleted before the failure stays deleted.
 * @since 2.0.0
 */
public suspend fun DiskDirectory.deleteRecursively(): Int = spot.run(FileOperation.Delete) { Trees.deleted(spot) }
