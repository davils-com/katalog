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

import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then

/**
 * Starts watching the directory at [path] for created, deleted and modified entries, the counterpart of
 * `Path.register` with a `WatchService`.
 *
 * Linux watches through inotify, macOS through FSEvents and Windows through `ReadDirectoryChangesW`; a recursive watch
 * on Linux and on the JDK registers every directory below [path] as it appears, bounded by
 * [LocalFilesConfiguration.maxWalkEntries].
 *
 * @param path the path of the directory.
 * @param isRecursive whether the directories below it are watched as well.
 * @return the watch, which the caller closes.
 * @since 2.0.0
 */
public suspend fun LocalFiles.watch(path: FilePath, isRecursive: Boolean = false): FilesResult<FileWatch> = performed(
    path,
) {
    val limits = WatchLimits(
        capacity = configuration.watchCapacity,
        maxDirectories = configuration.maxWalkEntries,
        maxListEntries = configuration.maxListEntries,
    )
    val watched = absoluteOf(path).then { absolute -> backend.watch(absolute, isRecursive, limits) }
    watched.map { handle -> FileWatch(path = path, isRecursive = isRecursive, files = this, handle = handle) }
}
