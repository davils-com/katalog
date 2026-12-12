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

package com.davils.katalog.files.internal.path

internal object PathAlgebra {
    private const val PARENT: String = ".."

    fun normalized(names: List<String>, canClimb: Boolean): List<String> {
        val result = ArrayList<String>(names.size)
        names.forEach { name -> step(result = result, name = name, canClimb = canClimb) }
        return result
    }

    fun relativeNames(from: List<String>, to: List<String>): List<String>? {
        val pairs = from.zip(to)
        val common = pairs.takeWhile { pair -> pair.first == pair.second }.size
        val climbs = from.subList(fromIndex = common, toIndex = from.size)
        if (climbs.any(PathNames::isParent)) return null
        return List(climbs.size) { PARENT } + to.subList(fromIndex = common, toIndex = to.size)
    }

    fun canClimb(root: PathRoot?): Boolean = root == null || root is PathRoot.DriveRelative

    fun anchoredRoot(root: PathRoot?): PathRoot? {
        val drive = root as? PathRoot.DriveRelative
        return drive?.let { relative -> PathRoot.Drive(relative.letter) } ?: root
    }

    fun driveOf(root: PathRoot?): Char? = when (root) {
        is PathRoot.Drive -> root.letter
        is PathRoot.DriveRelative -> root.letter
        null, PathRoot.Slash, PathRoot.Backslash, is PathRoot.Share -> null
    }

    private fun step(result: MutableList<String>, name: String, canClimb: Boolean) {
        val isParent = PathNames.isParent(name)
        val isDroppable = result.isNotEmpty() && !PathNames.isParent(result.last())
        when {
            PathNames.isCurrent(name) -> Unit
            !isParent -> result.add(name)
            isDroppable -> result.removeAt(result.lastIndex)
            canClimb -> result.add(name)
        }
    }
}
