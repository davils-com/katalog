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

import com.davils.kore.core.annotation.DavilsDsl

/**
 * Declares how [DiskDirectory.walk] walks: `walk { maxDepth = 8; include("*.kt"); exclude("build") }`.
 *
 * The patterns are [Glob]s matched against the path of an entry relative to the start of the walk. An entry is
 * reported when it matches an included pattern, or when there is none, and no excluded one; an excluded directory is
 * not entered at all.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class WalkOptions internal constructor() {
    internal val included: MutableList<Glob> = ArrayList()
    internal val excluded: MutableList<Glob> = ArrayList()

    /**
     * How many levels below the start are visited, `0` for the start alone; `null`, the default, for
     * [DiskLimits.maxWalkDepth].
     *
     * @since 2.0.0
     */
    public var maxDepth: Int? = null

    /**
     * Whether symbolic links are followed; without, the default, a link is reported as a [DiskLink] and never
     * entered.
     *
     * @since 2.0.0
     */
    public var followLinks: Boolean = false

    /**
     * Reports only the entries that match one of [patterns] or of the patterns of another `include`.
     *
     * @param patterns the patterns, read by [glob].
     * @throws IllegalArgumentException if a pattern is no glob.
     * @since 2.0.0
     */
    public fun include(vararg patterns: String) {
        patterns.mapTo(included, ::glob)
    }

    /**
     * Neither reports nor enters the entries that match one of [patterns].
     *
     * @param patterns the patterns, read by [glob].
     * @throws IllegalArgumentException if a pattern is no glob.
     * @since 2.0.0
     */
    public fun exclude(vararg patterns: String) {
        patterns.mapTo(excluded, ::glob)
    }
}
