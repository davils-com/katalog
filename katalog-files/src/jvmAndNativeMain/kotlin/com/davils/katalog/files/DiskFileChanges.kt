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
import com.davils.katalog.files.internal.disk.Following
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private val FOLLOW_INTERVAL: Duration = 250.milliseconds

/**
 * Watches the file and emits every change of it: [Change.Created], [Change.Modified], [Change.Deleted],
 * [Change.Moved] where the backend reports it, and [Change.Overflow] when changes were lost.
 *
 * The directory of the file is watched, by the operating system where [FilesCapabilities.isNativeWatch] says so and
 * by polling elsewhere; the paths of the changes are absolute. The watch starts when the flow is collected and ends
 * when the collection does; changes before that are not seen. Once the directory of the file is deleted or moved away,
 * the flow fails as that of [DiskDirectory.changes] does.
 *
 * @return the cold flow of changes, which never completes by itself.
 * @throws FileException when collected, if the directory of the file is missing, gone or cannot be watched, with
 * [FileOperation.Watch].
 * @since 2.0.0
 */
public fun DiskFile.changes(): Flow<Change> = ChangeFeed.changes(spot, isRecursive = false, isFile = true)

/**
 * Emits the lines written to the file from now on, as `tail -f` does: `follow().collect { line -> println(line) }`.
 *
 * The file is checked every [interval] for new lines. A file that shrinks was truncated and is read again from its
 * start; a file replaced by another under the same path, as a rotation of logs does, is followed from the start of the
 * new file. A replaced file is recognised by its [FileKey]: on a backend without one, the JDK on Windows, it is
 * recognised only once it is shorter than what was read. A line is emitted once its line break was written.
 *
 * @param fromStart whether the lines already in the file are emitted first.
 * @param interval how long to wait between two checks.
 * @return the cold flow of lines, which never completes by itself.
 * @throws IllegalArgumentException if [interval] is not positive.
 * @throws FileException when collected, if the file is missing when the flow starts, a line is longer than
 * [DiskLimits.maxLineLength] or no valid UTF-8, or a read fails, with [FileOperation.Read].
 * @since 2.0.0
 */
public fun DiskFile.follow(fromStart: Boolean = false, interval: Duration = FOLLOW_INTERVAL): Flow<String> {
    require(interval.isPositive()) { "The interval of following a file is positive" }
    return Following.lines(spot = spot, isFromStart = fromStart, interval = interval)
}
