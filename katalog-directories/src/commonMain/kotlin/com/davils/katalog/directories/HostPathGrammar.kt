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

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FilePathProblem
import com.davils.katalog.files.PathStyle

private const val CURRENT: String = "."
private const val PARENT: String = ".."
private val PROBLEMS: Map<FilePathProblem, HostPathProblem> = mapOf(
    FilePathProblem.TooLong to HostPathProblem.TooLong,
    FilePathProblem.InvalidRoot to HostPathProblem.NotAbsolute,
    FilePathProblem.DeviceNamespace to HostPathProblem.DeviceNamespace,
    FilePathProblem.ReservedName to HostPathProblem.ReservedName,
    FilePathProblem.TrailingDotOrSpace to HostPathProblem.TrailingDotOrSpace,
    FilePathProblem.NameTooLong to HostPathProblem.NameTooLong,
)

internal object HostPathGrammar {
    private val pathChecks: List<Check<FilePath>> = listOf(
        Check(HostPathProblem.NotAbsolute) { path -> !path.isAbsolute },
        Check(HostPathProblem.ParentName) { path -> PARENT in path.names },
        Check(HostPathProblem.InvalidCharacter) { path -> path.names.any(::hasControlCharacter) },
    )

    private val nameChecks: List<Check<String>> = listOf(
        Check(HostPathProblem.InvalidCharacter) { name -> name == CURRENT },
        Check(HostPathProblem.ParentName) { name -> name == PARENT },
        Check(HostPathProblem.InvalidCharacter) { name -> hasControlCharacter(name) },
    )

    fun parse(text: String, style: PathStyle): ParsedHostPath {
        val path = FilePath.parseOrNull(text, style)?.takeIf { text.isNotEmpty() }
            ?: return ParsedHostPath.Invalid(problemOfText(text, style))
        val problem = pathChecks.firstOrNull { check -> check.isBrokenBy(path) }?.problem
        return problem?.let { found ->
            ParsedHostPath.Invalid(
                found,
            )
        } ?: ParsedHostPath.Valid(HostPath(path.normalized()))
    }

    fun problemOfName(name: String, style: PathStyle): HostPathProblem? {
        val fileProblem = FilePath.problemOfName(name, style)?.let(::problemOf)
        return fileProblem ?: nameChecks.firstOrNull { check -> check.isBrokenBy(name) }?.problem
    }

    private fun problemOfText(text: String, style: PathStyle): HostPathProblem {
        val problem = FilePath.problemOf(text, style) ?: return HostPathProblem.Empty
        return problemOf(problem)
    }

    private fun problemOf(problem: FilePathProblem): HostPathProblem =
        PROBLEMS[problem] ?: HostPathProblem.InvalidCharacter

    private fun hasControlCharacter(name: String): Boolean = name.any { character -> character.isISOControl() }

    private class Check<T>(val problem: HostPathProblem, val isBrokenBy: (T) -> Boolean)
}
