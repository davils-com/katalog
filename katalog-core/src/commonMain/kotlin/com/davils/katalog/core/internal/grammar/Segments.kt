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

package com.davils.katalog.core.internal.grammar

import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.PathProblem

internal object Segments {
    fun normalise(text: String, base: List<String>): Parsed<List<String>, PathProblem> {
        if (text.length > FileSystemLimits.MAX_PATH_LENGTH) return Parsed.Invalid(PathProblem.TooLong)
        val segments = ArrayList(base)
        var problem: PathProblem? = null
        val parts = text.split(SEPARATOR)
        var index = 0
        while (problem == null && index < parts.size) {
            problem = accept(parts[index], segments)
            index++
        }
        return problem?.let { found -> Parsed.Invalid(found) } ?: Parsed.Valid(segments)
    }

    fun validated(segments: List<String>): PathProblem? {
        if (segments.size > FileSystemLimits.MAX_DEPTH) return PathProblem.TooDeep
        return segments.firstNotNullOfOrNull { segment -> Names.problemOf(segment) }
    }

    private fun accept(part: String, segments: MutableList<String>): PathProblem? {
        if (part.isEmpty() || part == CURRENT) return null
        return climbed(part, segments) ?: appended(part, segments)
    }

    private fun climbed(part: String, segments: MutableList<String>): PathProblem? {
        if (part != PARENT) return null
        val removed = segments.removeLastOrNull()
        return PathProblem.EscapesRoot.takeIf { removed == null }
    }

    private fun appended(part: String, segments: MutableList<String>): PathProblem? {
        if (part == PARENT) return null
        val problem = Names.problemOf(
            part,
        ) ?: PathProblem.TooDeep.takeIf { segments.size >= FileSystemLimits.MAX_DEPTH }
        if (problem == null) segments += part
        return problem
    }
}
