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

package com.davils.katalog.core.event

import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList

/**
 * The events one change of the snapshot of a file system produced, delivered together.
 *
 * @property version the version of the snapshot after the change.
 * @param events the events, in the order they happened.
 * @property origin where the changes come from.
 * @since 1.0.0
 */
public class FileChangeBatch internal constructor(
    public val version: Long,
    events: List<FileEvent>,
    public val origin: ChangeOrigin,
) {
    /**
     * The events, in the order they happened.
     *
     * @since 1.0.0
     */
    public val events: List<FileEvent> = events.immutableList()

    /**
     * Whether the batch has no event.
     *
     * @since 1.0.0
     */
    public val isEmpty: Boolean get() = events.isEmpty()

    /**
     * The paths the events concern, the targets of moves included, in the order they first appear.
     *
     * @since 1.0.0
     */
    public val paths: Set<Path>
        get() = events.flatMapTo(
            LinkedHashSet(),
        ) { event -> listOfNotNull(event.path, (event as? FileEvent.Moved)?.target) }

    /**
     * Returns the events that concern [path], or `null` if none does.
     *
     * An event concerns [path] if it lies at [path] or directly below it, or anywhere below it if [isRecursive], or
     * if it resynchronises a path that contains [path].
     *
     * @param path the path being watched.
     * @param isRecursive whether everything below [path] is watched.
     * @return the batch of the events that concern [path], or `null`.
     * @since 1.0.0
     */
    public fun under(path: Path, isRecursive: Boolean): FileChangeBatch? {
        val filtered = events.filter { event -> concerns(event, path, isRecursive) }
        if (filtered.isEmpty()) return null
        return FileChangeBatch(version, filtered, origin)
    }

    /**
     * Returns the batch with its version, its origin and the number of its events.
     *
     * @return the batch.
     * @since 1.0.0
     */
    override fun toString(): String = "FileChangeBatch(version=$version, origin=$origin, events=${events.size})"

    private fun concerns(event: FileEvent, path: Path, isRecursive: Boolean): Boolean {
        val isResynchronizedAbove = event is FileEvent.Resynchronized && path.startsWith(event.path)
        val target = (event as? FileEvent.Moved)?.target
        val isTargetWithin = target != null && isWithin(target, path, isRecursive)
        return isResynchronizedAbove || isWithin(event.path, path, isRecursive) || isTargetWithin
    }

    private fun isWithin(candidate: Path, path: Path, isRecursive: Boolean): Boolean {
        if (isRecursive) return candidate.startsWith(path)
        return candidate == path || candidate.parent == path
    }
}
