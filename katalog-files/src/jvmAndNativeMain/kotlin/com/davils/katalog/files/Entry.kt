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

import com.davils.katalog.files.internal.disk.Spot

/**
 * An entry of a [Disk] whose type is known: a [DiskFile], a [DiskDirectory] or a [DiskLink].
 *
 * A `when` over an entry is exhaustive, such as over the result of [DiskEntry.resolve] or of [DiskDirectory.list]:
 *
 * ```kotlin
 * when (val found = disk.entry(path).resolve()) {
 *     is DiskFile -> found.readText()
 *     is DiskDirectory -> found.list()
 *     is DiskLink -> found.target()
 *     null -> createDefault()
 * }
 * ```
 *
 * The operations every entry offers, such as `exists()`, `info()`, `delete()` or `setPermissions(...)`, are extension
 * functions of [Entry]. An entry is a handle, bound to its disk and path without reading anything; it is immutable and
 * safe to share between threads.
 *
 * @since 2.0.0
 */
public sealed class Entry(internal val spot: Spot) {
    /**
     * The disk the entry belongs to.
     *
     * @since 2.0.0
     */
    public val disk: Disk get() = spot.disk

    /**
     * The path of the entry, as it was given, relative or absolute.
     *
     * @since 2.0.0
     */
    public val path: FilePath get() = spot.path

    /**
     * The last name of [path], or an empty text for a root.
     *
     * @since 2.0.0
     */
    public val name: String get() = path.name.orEmpty()

    /**
     * The directory that contains the entry, or `null` when [path] has no parent.
     *
     * @since 2.0.0
     */
    public val parent: DiskDirectory? get() = spot.parent()?.let(::DiskDirectory)

    internal open val isFollowingReads: Boolean get() = spot.isFollowingReads
}
