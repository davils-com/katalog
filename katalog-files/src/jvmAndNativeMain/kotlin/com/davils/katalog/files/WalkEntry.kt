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

/**
 * An entry a walk of [DiskDirectory.walk] reached.
 *
 * @property entry the handle of the entry, typed as the walk found it: a link is a [DiskLink] unless the walk follows
 * links.
 * @property relativePath the path of the entry relative to the start of the walk, empty for the start itself.
 * @property depth how many levels below the start the entry lies, `0` for the start.
 * @property info what the walk read about the entry.
 * @since 2.0.0
 */
public class WalkEntry internal constructor(
    public val entry: Entry,
    public val relativePath: FilePath,
    public val depth: Int,
    public val info: FileInfo,
) {
    /**
     * The path of the entry, the path of the start resolved with [relativePath].
     *
     * @since 2.0.0
     */
    public val path: FilePath get() = entry.path

    override fun equals(other: Any?): Boolean =
        other is WalkEntry && entry == other.entry && depth == other.depth && info == other.info

    override fun hashCode(): Int = 31 * (31 * entry.hashCode() + depth) + info.hashCode()

    override fun toString(): String = "WalkEntry(depth=$depth, type=${info.type})"
}
