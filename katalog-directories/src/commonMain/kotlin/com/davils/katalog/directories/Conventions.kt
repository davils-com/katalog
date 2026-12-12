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

package com.davils.katalog.directories

import com.davils.katalog.files.PathStyle

private const val LIST_SEPARATOR: Char = ':'
private const val POSIX_HOME: String = "HOME"
private const val WINDOWS_HOME: String = "USERPROFILE"

internal class Conventions(configuration: DirectoriesConfiguration) {
    private val environment = configuration.environment
    private val refused: MutableSet<String> = mutableSetOf()

    val style: PathStyle = configuration.style

    val leaf: String = StorageDirectories.leafOf(
        application = configuration.application,
        qualifier = configuration.qualifier,
    )

    val home: HostPath? = reported(configuration.home) ?: belowVariable(homeVariable())

    val temporary: HostPath? = reported(configuration.temporaryDirectory)

    val refusedVariables: List<String> get() = refused.toList()

    fun belowVariable(name: String, names: List<String> = emptyList()): HostPath? {
        val value = environment.variable(name)?.takeIf { text -> text.isNotEmpty() } ?: return null
        val path = HostPath.parseOrNull(value, style)?.resolveOrNull(names)
        if (path == null) refused += name
        return path
    }

    fun posixVariables(name: String): List<HostPath>? {
        val value = environment.variable(name)?.takeIf { text -> text.isNotEmpty() } ?: return null
        val parts = value.split(LIST_SEPARATOR).filter { part -> part.isNotEmpty() }
        val kept = parts.take(DirectoriesLimits.MAX_SEARCH_PATHS)
        val paths = kept.mapNotNull { part -> HostPath.parseOrNull(part, style) }
        if (paths.size != parts.size) refused += name
        return paths.takeIf { found -> found.isNotEmpty() }
    }

    fun below(base: HostPath?, names: List<String>): HostPath? = base?.resolveOrNull(names)

    fun located(area: StorageArea, path: HostPath?, gap: StorageGap = StorageGap.HomeUnknown): StorageLocation =
        path?.let { found -> StorageLocation.Resolved(area, found) } ?: StorageLocation.Missing(area, gap)

    fun root(text: String): HostPath = HostPath.parse(text, style)

    private fun reported(text: String?): HostPath? = text?.let { found -> HostPath.parseOrNull(found, style) }

    private fun homeVariable(): String = when (style) {
        PathStyle.Posix -> POSIX_HOME
        PathStyle.Windows -> WINDOWS_HOME
    }
}
