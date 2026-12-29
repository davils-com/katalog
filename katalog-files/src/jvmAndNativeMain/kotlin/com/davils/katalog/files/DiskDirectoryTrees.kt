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

import com.davils.katalog.files.internal.disk.ChangeFeed
import com.davils.katalog.files.internal.disk.Trees
import com.davils.katalog.files.internal.disk.Walking
import com.davils.kore.core.size.DataSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.fold
import kotlinx.coroutines.flow.mapNotNull

/**
 * Walks the tree below the directory, depth first and sorted by name, and emits every entry it reaches, the
 * directory itself first: `walk { maxDepth = 8; include("*.kt"); exclude("build") }`.
 *
 * The walk is bounded by [DiskLimits.maxWalkDepth] and [DiskLimits.maxWalkEntries]; it never follows a symbolic link
 * unless `followLinks` asks for it, and then refuses a link that leads back up the tree. The directories on the way
 * stay open while the flow is collected and are closed when it completes, fails or is cancelled.
 *
 * @param options declares the depth, the patterns and whether links are followed.
 * @return the cold flow of entries.
 * @throws IllegalArgumentException if a pattern is no glob or `maxDepth` lies outside `0` and
 * [DiskLimits.maxWalkDepth].
 * @throws FileException when collected, if the directory is missing, a limit is reached, with
 * [FileError.LimitExceeded], a link leads back up the tree, with [FileError.LinkLoop], or a directory cannot be read,
 * all with [FileOperation.Walk].
 * @since 2.0.0
 */
public fun DiskDirectory.walk(options: WalkOptions.() -> Unit = {}): Flow<WalkEntry> {
    val declared = WalkOptions().apply(options)
    val limit = disk.configuration.limits.maxWalkDepth
    val depth = declared.maxDepth ?: limit
    require(depth in 0..limit) { "The depth of a walk lies between 0 and the configured depth" }
    return Walking.walked(spot = spot, options = declared, maxDepth = depth)
}

/**
 * Finds the files below the directory whose path relative to it matches [pattern], such as `find("*.log")`.
 *
 * @param pattern the pattern, read by [glob].
 * @return the cold flow of files, as [walk] emits them.
 * @throws IllegalArgumentException if [pattern] is no glob.
 * @throws FileException when collected, as [walk] does.
 * @since 2.0.0
 */
public fun DiskDirectory.find(pattern: String): Flow<DiskFile> = find(glob(pattern))

/**
 * Finds the files below the directory whose path relative to it matches [glob].
 *
 * @param glob the pattern.
 * @return the cold flow of files, as [walk] emits them.
 * @throws FileException when collected, as [walk] does.
 * @since 2.0.0
 */
public fun DiskDirectory.find(glob: Glob): Flow<DiskFile> {
    val maxDepth = disk.configuration.limits.maxWalkDepth
    val found = Walking.walked(spot = spot, options = WalkOptions(), maxDepth = maxDepth)
    return found.mapNotNull { entry -> (entry.entry as? DiskFile)?.takeIf { entry.relativePath matches glob } }
}

/**
 * Adds up the lengths of every regular file below the directory, without following links.
 *
 * @return the total length.
 * @throws FileException as [walk] does when collected.
 * @since 2.0.0
 */
public suspend fun DiskDirectory.size(): DataSize = walk().fold(DataSize.ZERO) { total, entry ->
    total + (entry.info.size.takeIf { entry.info.isFile } ?: DataSize.ZERO)
}

/**
 * Mirrors the directory into [mirror]: copies what is new or changed, by type, length and time of modification, and
 * with `delete()` deletes what only the mirror holds: `syncTo(mirror) { delete() }`.
 *
 * Copied files keep their times and permissions, so that the next mirror finds them unchanged; links are copied as
 * links. A missing mirror is created with its parents.
 *
 * @param mirror the directory to mirror into; it must not lie inside this directory.
 * @param options declares whether surplus entries of the mirror are deleted.
 * @return the number of entries created, replaced or deleted in the mirror.
 * @throws FileException if the directory is missing, the mirror lies inside it, with [FileError.InvalidPath], a limit
 * of [DiskLimits] is reached, or a copy or deletion fails, all with [FileOperation.Mirror].
 * @since 2.0.0
 */
public suspend fun DiskDirectory.syncTo(mirror: DiskDirectory, options: SyncOptions.() -> Unit = {}): Int {
    val declared = SyncOptions().apply(options)
    return mirror.spot.run(FileOperation.Mirror) {
        Trees.synced(source = spot, mirror = mirror.spot, isDeleting = declared.isDeleting)
    }
}

/**
 * Watches the directory and emits its changes: [Change.Created], [Change.Modified], [Change.Deleted], [Change.Moved]
 * where the backend reports it, and [Change.Overflow] when changes were lost.
 *
 * The operating system watches where [FilesCapabilities.isNativeWatch] says so; elsewhere the directory is polled.
 * The paths of the changes are absolute. The watch starts when the flow is collected and ends with the collection.
 *
 * Once the directory is deleted or moved away while it is watched, or a directory above it is, the flow emits the
 * changes that are left and fails with [FileError.NotFound]; collect it again to watch what is at the path by then. The
 * native watcher of Windows on the JVM does not promise that.
 *
 * @param recursive whether the directories below are watched as well.
 * @return the cold flow of changes, which never completes by itself.
 * @throws FileException when collected, if the directory is missing or gone, the watch of a large tree reaches a limit
 * of [DiskLimits], or it cannot be watched, with [FileOperation.Watch].
 * @since 2.0.0
 */
public fun DiskDirectory.changes(recursive: Boolean = false): Flow<Change> =
    ChangeFeed.changes(spot, isRecursive = recursive, isFile = false)
