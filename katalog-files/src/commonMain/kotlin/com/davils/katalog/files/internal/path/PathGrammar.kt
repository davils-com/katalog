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

import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.FilePathProblem
import com.davils.katalog.files.PathStyle

private const val POSIX_SEPARATOR: Char = '/'
private const val WINDOWS_SEPARATOR: Char = '\\'

internal object PathGrammar {
    fun parse(text: String, style: PathStyle): PathOutcome {
        if (text.length > FileLimits.MAX_PATH_LENGTH) return PathOutcome.Invalid(FilePathProblem.TooLong)
        return when (style) {
            PathStyle.Posix -> parsePosix(text)
            PathStyle.Windows -> parseWindows(text.replace(oldChar = POSIX_SEPARATOR, newChar = WINDOWS_SEPARATOR))
        }
    }

    fun named(style: PathStyle, root: PathRoot?, parts: List<String>): PathOutcome {
        val names = parts.filter { part -> part.isNotEmpty() }
        val problem = names.firstNotNullOfOrNull { name -> PathNames.problemOf(name, style) }
        if (problem != null) return PathOutcome.Invalid(problem)
        return PathOutcome.of(style = style, root = root, names = names)
    }

    private fun parsePosix(text: String): PathOutcome {
        val root = PathRoot.Slash.takeIf { text.startsWith(POSIX_SEPARATOR) }
        return named(style = PathStyle.Posix, root = root, parts = text.split(POSIX_SEPARATOR))
    }

    private fun parseWindows(text: String): PathOutcome = when (val rooted = WindowsRoots.rootOf(text)) {
        is WindowsRoots.Rooted.Found -> {
            named(style = PathStyle.Windows, root = rooted.root, parts = rooted.rest.split(WINDOWS_SEPARATOR))
        }

        is WindowsRoots.Rooted.Refused -> {
            PathOutcome.Invalid(rooted.problem)
        }
    }
}
