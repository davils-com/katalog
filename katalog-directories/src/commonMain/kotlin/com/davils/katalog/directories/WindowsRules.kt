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

private const val APP_DATA: String = "AppData"
private const val ROAMING: String = "Roaming"
private const val LOCAL: String = "Local"
private const val TEMP: String = "Temp"
private const val PROGRAM_DATA: String = "C:\\ProgramData"
private const val LOCAL_APP_DATA: String = "LOCALAPPDATA"

internal class WindowsRules(private val conventions: Conventions) : StorageRules {
    private val leaf: String = conventions.leaf
    private val home: HostPath? = conventions.home

    override fun user(area: StorageArea): StorageLocation {
        val path = when (area) {
            StorageArea.Config,
            StorageArea.Data,
            -> {
                conventions.belowVariable("APPDATA", listOf(leaf, area.identifier))
                    ?: conventions.below(home, listOf(APP_DATA, ROAMING, leaf, area.identifier))
            }

            StorageArea.Cache,
            StorageArea.State,
            StorageArea.Logs,
            -> {
                conventions.belowVariable(LOCAL_APP_DATA, listOf(leaf, area.identifier))
                    ?: conventions.below(home, listOf(APP_DATA, LOCAL, leaf, area.identifier))
            }

            StorageArea.Runtime -> {
                runtime()
            }
        }
        return conventions.located(area, path)
    }

    override fun system(area: StorageArea): List<HostPath> {
        val path = when (area) {
            StorageArea.Config,
            StorageArea.Data,
            StorageArea.Cache,
            StorageArea.State,
            StorageArea.Logs,
            -> {
                conventions.belowVariable("PROGRAMDATA", listOf(leaf, area.identifier))
                    ?: conventions.below(conventions.root(PROGRAM_DATA), listOf(leaf, area.identifier))
            }

            StorageArea.Runtime -> {
                null
            }
        }
        return listOfNotNull(path)
    }

    private fun runtime(): HostPath? {
        val temporary = conventions.belowVariable("TEMP", listOf(leaf))
            ?: conventions.belowVariable("TMP", listOf(leaf))
            ?: conventions.below(conventions.temporary, listOf(leaf))
        return temporary ?: conventions.belowVariable(LOCAL_APP_DATA, listOf(TEMP, leaf))
            ?: conventions.below(home, listOf(APP_DATA, LOCAL, TEMP, leaf))
    }
}
