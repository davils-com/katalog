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

import com.davils.knot.platform.HostRuntime
import com.davils.knot.platform.HostSystem

internal class DirectoryResolution(private val configuration: DirectoriesConfiguration) {
    private val conventions = Conventions(configuration)

    fun resolve(): StorageDirectories {
        val rules = rules()
        val locations = StorageArea.entries.associateWith { area -> userLocation(area, rules) }
        val shared = StorageArea.entries.associateWith { area -> systemPaths(area, rules) }
        return StorageDirectories(
            application = configuration.application,
            qualifier = configuration.qualifier,
            style = configuration.style,
            locations = locations,
            systemPaths = shared,
            refusedVariables = conventions.refusedVariables,
        )
    }

    private fun userLocation(area: StorageArea, rules: StorageRules): StorageLocation {
        val portable = configuration.portableRoot?.resolveOrNull(listOf(area.identifier))
        val chosen = configuration.overrides[area] ?: portable ?: return rules.user(area)
        return StorageLocation.Resolved(area, chosen)
    }

    private fun systemPaths(area: StorageArea, rules: StorageRules): List<HostPath> {
        if (configuration.portableRoot != null) return emptyList()
        return rules.system(area)
    }

    private fun rules(): StorageRules {
        val runtime = configuration.host.runtime
        val isUnreachable = runtime.isWeb || runtime == HostRuntime.UnknownWasm
        if (isUnreachable) return UnsupportedRules(StorageGap.RuntimeUnsupported)
        return systemRules()
    }

    private fun systemRules(): StorageRules {
        val conventionsOf = rulesBySystem[configuration.host.system]
        return conventionsOf?.invoke(conventions) ?: UnsupportedRules(StorageGap.SystemUnknown)
    }

    private companion object {
        private val rulesBySystem: Map<HostSystem, (Conventions) -> StorageRules> = mapOf(
            HostSystem.Linux to ::XdgRules,
            HostSystem.FreeBsd to ::XdgRules,
            HostSystem.MacOs to ::MacOsRules,
            HostSystem.Windows to ::WindowsRules,
        )
    }
}
