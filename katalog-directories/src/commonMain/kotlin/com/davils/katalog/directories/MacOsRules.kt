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

private const val LIBRARY: String = "Library"
private const val SUPPORT: String = "Application Support"
private const val CACHES: String = "Caches"
private const val LOGS: String = "Logs"
private const val RUNTIME: String = "runtime"

internal class MacOsRules(private val conventions: Conventions) : StorageRules {
    private val leaf: String = conventions.leaf
    private val home: HostPath? = conventions.home

    override fun user(area: StorageArea): StorageLocation {
        val path = when (area) {
            StorageArea.Config,
            StorageArea.Data,
            StorageArea.State,
            -> conventions.below(home, listOf(LIBRARY, SUPPORT, leaf, area.identifier))

            StorageArea.Cache -> conventions.below(home, listOf(LIBRARY, CACHES, leaf))

            StorageArea.Logs -> conventions.below(home, listOf(LIBRARY, LOGS, leaf))

            StorageArea.Runtime -> runtime()
        }
        return conventions.located(area, path)
    }

    override fun system(area: StorageArea): List<HostPath> {
        val library = conventions.root("/Library")
        val path = when (area) {
            StorageArea.Config,
            StorageArea.Data,
            StorageArea.State,
            -> conventions.below(library, listOf(SUPPORT, leaf, area.identifier))

            StorageArea.Cache -> conventions.below(library, listOf(CACHES, leaf))

            StorageArea.Logs -> conventions.below(library, listOf(LOGS, leaf))

            StorageArea.Runtime -> conventions.below(conventions.root("/var/run"), listOf(leaf))
        }
        return listOfNotNull(path)
    }

    private fun runtime(): HostPath? {
        val temporary = conventions.belowVariable("TMPDIR", listOf(leaf))
            ?: conventions.below(conventions.temporary, listOf(leaf))
        return temporary ?: conventions.below(home, listOf(LIBRARY, CACHES, leaf, RUNTIME))
    }
}
