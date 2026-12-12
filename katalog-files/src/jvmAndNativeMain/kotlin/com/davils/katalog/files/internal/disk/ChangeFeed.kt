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

import com.davils.katalog.files.Change
import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileOperation
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.WatchEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.yield

private const val POLL_MILLIS: Long = 100

internal object ChangeFeed {
    fun limitsOf(limits: DiskLimits): WatchLimits = WatchLimits(
        capacity = limits.watchCapacity,
        maxDirectories = limits.maxWalkEntries,
        maxListEntries = limits.maxListEntries,
    )

    fun changes(spot: Spot, isRecursive: Boolean, isFile: Boolean): Flow<Change> = flow {
        val absolute = spot.run(FileOperation.Watch) { spot.absolute() }
        if (!isFile) spot.run(FileOperation.Watch) { directoryChecked(spot) }
        val watched = absolute.parent?.takeIf { isFile } ?: absolute
        val handle = spot.run(FileOperation.Watch) {
            spot.backend.watch(watched, isRecursive, limitsOf(spot.limits))
        }
        try {
            while (true) {
                val batch = spot.run(FileOperation.Watch) { handle.next(POLL_MILLIS) }
                val changes = batch.map(::changeOf).filter { change -> !isFile || isAbout(change, absolute) }
                changes.forEach { change -> emit(change) }
                if (batch.isEmpty()) yield()
            }
        } finally {
            handle.close()
        }
    }

    private fun directoryChecked(spot: Spot): Raw<Unit> {
        val found = Inspections.attributes(spot, isFollowing = true)
        return found.then { attributes ->
            FileError.NotDirectory.failed().takeUnless { attributes.isDirectory } ?: done
        }
    }

    fun changeOf(event: WatchEvent): Change = when (event) {
        is WatchEvent.Created -> Change.Created(event.path)
        is WatchEvent.Modified -> Change.Modified(event.path)
        is WatchEvent.Deleted -> Change.Deleted(event.path)
        is WatchEvent.Moved -> Change.Moved(from = event.from, path = event.path)
        is WatchEvent.Overflow -> Change.Overflow(event.path)
    }

    private fun isAbout(change: Change, file: FilePath): Boolean =
        change.path == file || change is Change.Overflow || (change as? Change.Moved)?.from == file
}
