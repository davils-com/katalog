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

package com.davils.katalog.local.internal.host

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits

internal object NameRules {
    fun isValid(name: String, style: PathStyle): Boolean =
        HostPath.problemOfName(name, style) == null && !StagingNames.isStaging(name)

    fun problemOf(names: List<String>, style: PathStyle): HostFailure? {
        if (names.size > LocalLimits.MAX_DEPTH) return HostFailure.InvalidName
        return HostFailure.InvalidName.takeIf { names.any { name -> !isValid(name, style) } }
    }

    fun foldedDuplicates(names: List<String>, style: PathStyle): Set<String> {
        if (style == PathStyle.Posix) return emptySet()
        val byFold = names.groupBy { name -> fold(name) }
        val collisions = byFold.values.filter { group -> group.size > 1 }
        return collisions.flatten().toSet()
    }

    fun fold(name: String): String = name.uppercase()

    fun isSame(first: List<String>, second: List<String>, style: PathStyle): Boolean = when (style) {
        PathStyle.Posix -> first == second
        PathStyle.Windows -> first.map(::fold) == second.map(::fold)
    }
}
