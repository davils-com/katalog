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

package com.davils.katalog.directories

import com.davils.katalog.files.PathStyle
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.collection.immutableMap

/**
 * The directories the operating system gives one application: one directory of the user for every [StorageArea] and
 * the directories every user of the machine shares.
 *
 * Created by [directories], which only computes paths: nothing is read from or written to the disk, and a resolved
 * directory may not exist yet. Every path is absolute. A path that follows the conventions of the operating system
 * contains the [leaf] of the application once, so two applications never share it; a path below a portable root is
 * the root followed by the identifier of its [StorageArea], and an override is taken as it was declared.
 *
 * Environment variables such as `XDG_CONFIG_HOME` are taken only when their value is an absolute [HostPath] of the
 * system; a relative, malformed or overlong value is ignored, as the XDG Base Directory specification demands, and its
 * name, never its value, is listed in [refusedVariables]. The paths are derived from environment variables, so
 * [toString] shows no path.
 *
 * The value is immutable and safe to share between threads, and exists on the JVM, on Wasm and on Kotlin/Native.
 *
 * @property application the name of the application.
 * @property qualifier the qualifier that tells installations of one application apart, or `null`.
 * @property style the style of every path.
 * @since 1.0.0
 */
public class StorageDirectories internal constructor(
    public val application: String,
    public val qualifier: String?,
    public val style: PathStyle,
    locations: Map<StorageArea, StorageLocation>,
    systemPaths: Map<StorageArea, List<HostPath>>,
    refusedVariables: List<String>,
) {
    private val locations: Map<StorageArea, StorageLocation> = locations.immutableMap()
    private val systemPaths: Map<StorageArea, List<HostPath>> = systemPaths.immutableMap()

    /**
     * The names of the environment variables whose values were ignored, sorted; never their values.
     *
     * @since 1.0.0
     */
    public val refusedVariables: List<String> = refusedVariables.sorted().immutableList()

    /**
     * The name of the folder of the application: [application], or `<application>-<qualifier>` with a qualifier.
     *
     * @since 1.0.0
     */
    public val leaf: String get() = leafOf(application, qualifier)

    /**
     * Why each area that has no directory of the user has none.
     *
     * @since 1.0.0
     */
    public val gaps: Map<StorageArea, StorageGap>
        get() {
            val missing = locations.values.filterIsInstance<StorageLocation.Missing>()
            return missing.associate { location -> location.area to location.gap }.immutableMap()
        }

    private val facts: List<Any?>
        get() = listOf(application, qualifier, style, locations, systemPaths, refusedVariables)

    /**
     * Returns the directory of the user for [area], or why there is none.
     *
     * @param area the area to look up.
     * @return the location of the area.
     * @since 1.0.0
     */
    public fun location(area: StorageArea): StorageLocation = locations.getValue(area)

    /**
     * Returns the directory of the user for [area], or `null` if there is none.
     *
     * @param area the area to look up.
     * @return the path, or `null`.
     * @since 1.0.0
     */
    public fun pathOrNull(area: StorageArea): HostPath? = location(area).pathOrNull

    /**
     * Returns the directory of the user for [area].
     *
     * @param area the area to look up.
     * @return the path.
     * @throws IllegalStateException if the area has no directory; the message names the [StorageGap].
     * @since 1.0.0
     */
    public fun path(area: StorageArea): HostPath {
        val location = location(area)
        return location.pathOrNull ?: error("The storage area $area has no directory: ${gaps[area]}")
    }

    /**
     * Returns the directories every user of the machine shares for [area], most important first, such as the
     * directories of `XDG_CONFIG_DIRS`; empty where the system has none or the program runs in a portable root.
     *
     * @param area the area to look up.
     * @return the shared directories.
     * @since 1.0.0
     */
    public fun systemPaths(area: StorageArea): List<HostPath> = systemPaths.getValue(area)

    /**
     * Returns where to look for a file of [area]: the directory of the user first, then [systemPaths], as the XDG
     * Base Directory specification orders a search.
     *
     * @param area the area to look up.
     * @return the directories to search, most important first.
     * @since 1.0.0
     */
    public fun searchPaths(area: StorageArea): List<HostPath> =
        (listOfNotNull(pathOrNull(area)) + systemPaths(area)).immutableList()

    override fun equals(other: Any?): Boolean = other is StorageDirectories && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String {
        val resolved = StorageArea.entries.filter { area -> pathOrNull(area) != null }
        return "StorageDirectories(leaf=$leaf, style=$style, resolved=$resolved, gaps=$gaps, " +
            "refusedVariables=$refusedVariables)"
    }

    internal companion object {
        fun leafOf(application: String, qualifier: String?): String =
            qualifier?.let { found -> "$application-$found" } ?: application
    }
}
