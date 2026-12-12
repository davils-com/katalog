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

import com.davils.katalog.files.internal.disk.Walker

/**
 * Walks the tree at [start] depth first, the counterpart of `Files.walk`: the start comes first, every directory
 * before its entries, the entries of a directory sorted by name.
 *
 * The walk is bounded: it descends at most [maxDepth] levels and fails with [FileError.LimitExceeded] once it reached
 * [LocalFilesConfiguration.maxWalkEntries] entries or a directory holds more than
 * [LocalFilesConfiguration.maxListEntries]. Following links, a link back to a directory on the current branch fails
 * with [FileError.LinkLoop]. Entries that change during the walk may be missed or reported in a state they no longer
 * have.
 *
 * @param start the path the walk starts at.
 * @param isFollowingLinks whether symbolic links are followed; without, a link is reported as it is and never
 * entered.
 * @param maxDepth how many levels below the start are visited, `0` for the start alone; at most
 * [LocalFilesConfiguration.maxWalkDepth].
 * @return the entries.
 * @throws IllegalArgumentException if [maxDepth] is negative or beyond the configured depth.
 * @since 2.0.0
 */
public suspend fun LocalFiles.walk(
    start: FilePath,
    isFollowingLinks: Boolean = false,
    maxDepth: Int = configuration.maxWalkDepth,
): FilesResult<List<WalkEntry>> {
    require(maxDepth in 0..configuration.maxWalkDepth) { "The depth of a walk lies between 0 and the configured depth" }
    val walker = Walker(configuration = configuration, isFollowingLinks = isFollowingLinks, maxDepth = maxDepth)
    return performed(start) { located(start) { parent, name -> walker.walked(parent, name, start) } }
}

/**
 * Returns the entries of the tree at [start] that [predicate] accepts, the counterpart of `Files.find`, under the
 * bounds of [walk].
 *
 * @param start the path the walk starts at.
 * @param isFollowingLinks whether symbolic links are followed.
 * @param maxDepth how many levels below the start are visited.
 * @param predicate decides which entries are returned; it runs in the context of the walk and must not block.
 * @return the accepted entries.
 * @throws IllegalArgumentException if [maxDepth] is out of range.
 * @since 2.0.0
 */
public suspend fun LocalFiles.find(
    start: FilePath,
    isFollowingLinks: Boolean = false,
    maxDepth: Int = configuration.maxWalkDepth,
    predicate: (WalkEntry) -> Boolean,
): FilesResult<List<WalkEntry>> = walk(
    start = start,
    isFollowingLinks = isFollowingLinks,
    maxDepth = maxDepth,
).map { entries ->
    entries.filter(predicate)
}
