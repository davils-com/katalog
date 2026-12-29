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

private const val LOGS: String = "logs"
private const val RUNTIME: String = "runtime"
private const val CONFIG_HOME: String = "XDG_CONFIG_HOME"
private const val DATA_HOME: String = "XDG_DATA_HOME"
private const val CACHE_HOME: String = "XDG_CACHE_HOME"
private const val STATE_HOME: String = "XDG_STATE_HOME"
private const val RUNTIME_DIRECTORY: String = "XDG_RUNTIME_DIR"
private val CONFIG_FALLBACK: List<String> = listOf(".config")
private val DATA_FALLBACK: List<String> = listOf(".local", "share")
private val CACHE_FALLBACK: List<String> = listOf(".cache")
private val STATE_FALLBACK: List<String> = listOf(".local", "state")

internal class XdgRules(private val conventions: Conventions) : StorageRules {
    private val leaf: String = conventions.leaf

    override fun user(area: StorageArea): StorageLocation {
        val path = when (area) {
            StorageArea.Config -> {
                below(variable = CONFIG_HOME, fallback = CONFIG_FALLBACK, names = listOf(leaf))
            }

            StorageArea.Data -> {
                below(variable = DATA_HOME, fallback = DATA_FALLBACK, names = listOf(leaf))
            }

            StorageArea.Cache -> {
                below(variable = CACHE_HOME, fallback = CACHE_FALLBACK, names = listOf(leaf))
            }

            StorageArea.State -> {
                below(variable = STATE_HOME, fallback = STATE_FALLBACK, names = listOf(leaf))
            }

            StorageArea.Logs -> {
                below(variable = STATE_HOME, fallback = STATE_FALLBACK, names = listOf(leaf, LOGS))
            }

            StorageArea.Runtime -> {
                conventions.belowVariable(RUNTIME_DIRECTORY, listOf(leaf))
                    ?: below(variable = STATE_HOME, fallback = STATE_FALLBACK, names = listOf(leaf, RUNTIME))
            }
        }
        return conventions.located(area, path)
    }

    override fun system(area: StorageArea): List<HostPath> {
        val bases = when (area) {
            StorageArea.Config -> {
                conventions.posixVariables("XDG_CONFIG_DIRS") ?: listOf(conventions.root("/etc/xdg"))
            }

            StorageArea.Data -> {
                conventions.posixVariables("XDG_DATA_DIRS")
                    ?: listOf(conventions.root("/usr/local/share"), conventions.root("/usr/share"))
            }

            StorageArea.Cache -> {
                listOf(conventions.root("/var/cache"))
            }

            StorageArea.State -> {
                listOf(conventions.root("/var/lib"))
            }

            StorageArea.Logs -> {
                listOf(conventions.root("/var/log"))
            }

            StorageArea.Runtime -> {
                listOf(conventions.root("/run"))
            }
        }
        return bases.mapNotNull { base -> conventions.below(base, listOf(leaf)) }
    }

    private fun below(variable: String, fallback: List<String>, names: List<String>): HostPath? =
        conventions.belowVariable(variable, names) ?: conventions.below(conventions.home, fallback + names)
}
