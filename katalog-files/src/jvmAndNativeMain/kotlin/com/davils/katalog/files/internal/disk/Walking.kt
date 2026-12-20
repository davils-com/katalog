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

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileInfo
import com.davils.katalog.files.FileOperation
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.Glob
import com.davils.katalog.files.WalkEntry
import com.davils.katalog.files.WalkOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val WALK_BATCH: Int = 256

internal object Walking {
    fun walked(spot: Spot, options: WalkOptions, maxDepth: Int): Flow<WalkEntry> = flow {
        val included = options.included.toList()
        val excluded = options.excluded.toList()
        val isPruned = { relative: FilePath, _: FileAttributes -> excluded.any { glob -> relative matches glob } }
        val walker = Walker(
            limits = spot.limits,
            isFollowingLinks = options.followLinks,
            maxDepth = maxDepth,
            isPruned = isPruned,
            isSameDirectory = { first, second -> isSameDirectory(spot = spot, first = first, second = second) },
        )
        val start = FilePath.parse(text = "", style = spot.path.style)
        try {
            var batch = spot.run(FileOperation.Walk) {
                spot.inspected { parent, name -> walker.started(parent, name, start) }
            }
            while (batch.isNotEmpty() || !walker.isDone) {
                val reported = batch.filter { visit -> isIncluded(included, visit.relative) }
                reported.forEach { visit -> emit(entryOf(spot, visit)) }
                batch = spot.run(FileOperation.Walk) { walker.batch(WALK_BATCH) }
            }
        } finally {
            walker.close()
        }
    }

    private fun isSameDirectory(spot: Spot, first: FilePath, second: FilePath): Boolean {
        val same = Inspections.isSame(first = spot.child(first), second = spot.child(second), isFollowing = true)
        return same.valueOrNull() == true
    }

    private fun isIncluded(included: List<Glob>, relative: FilePath): Boolean =
        included.isEmpty() || included.any { glob -> relative matches glob }

    private fun entryOf(spot: Spot, visit: Walker.Visit): WalkEntry {
        val child = spot.child(visit.relative)
        return WalkEntry(
            entry = child.typed(visit.attributes),
            relativePath = visit.relative,
            depth = visit.depth,
            info = FileInfo(visit.attributes),
        )
    }
}
