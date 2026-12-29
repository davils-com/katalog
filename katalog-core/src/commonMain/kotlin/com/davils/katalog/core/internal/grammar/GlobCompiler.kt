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
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.GlobProblem

private const val ESCAPE: Char = '\\'
private const val ANY_DEPTH: String = "**"

internal object GlobCompiler {
    fun compile(pattern: String, sensitivity: CaseSensitivity): Parsed<List<GlobStep>, GlobProblem> {
        if (pattern.length > FileSystemLimits.MAX_GLOB_LENGTH) return Parsed.Invalid(GlobProblem.TooLong)
        return when (val segments = split(sensitivity.fold(pattern))) {
            is Parsed.Valid -> {
                shapeProblem(
                    segments.value,
                )?.let { found -> Parsed.Invalid(found) } ?: steps(segments.value)
            }

            is Parsed.Invalid -> {
                segments
            }
        }
    }

    private fun shapeProblem(segments: List<String>): GlobProblem? {
        val anyDepth = segments.count { segment -> segment == ANY_DEPTH }
        return GlobProblem.Empty.takeIf { segments.isEmpty() }
            ?: GlobProblem.TooDeep.takeIf { segments.size > FileSystemLimits.MAX_DEPTH }
            ?: GlobProblem.TooManyAnyDepth.takeIf { anyDepth > FileSystemLimits.MAX_GLOB_ANY_DEPTH }
    }

    private fun split(pattern: String): Parsed<List<String>, GlobProblem> {
        val segments = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        var isDangling = false
        while (index < pattern.length) {
            val character = pattern[index]
            val isEscape = character == ESCAPE
            isDangling = isEscape && index == pattern.lastIndex
            if (character == SEPARATOR) segments.finish(current)
            if (character != SEPARATOR) current.append(character)
            if (isEscape && !isDangling) current.append(pattern[index + 1])
            index += 2.takeIf { isEscape } ?: 1
        }
        segments.finish(current)
        return Parsed.Invalid(GlobProblem.DanglingEscape).takeIf { isDangling } ?: Parsed.Valid(segments)
    }

    private fun MutableList<String>.finish(current: StringBuilder) {
        if (current.isNotEmpty()) add(current.toString())
        current.clear()
    }

    private fun steps(segments: List<String>): Parsed<List<GlobStep>, GlobProblem> {
        val steps = ArrayList<GlobStep>(segments.size)
        var problem: GlobProblem? = null
        for (segment in segments) {
            val parsed = step(segment)
            parsed.valueOrNull()?.let { step -> steps += step }
            problem = problem ?: parsed.problemOrNull()
        }
        return problem?.let { invalid -> Parsed.Invalid(invalid) } ?: Parsed.Valid(steps)
    }

    private fun step(segment: String): Parsed<GlobStep, GlobProblem> {
        if (segment == ANY_DEPTH) return Parsed.Valid(GlobStep.AnyDepth)
        return when (val elements = GlobLexer(segment).elements()) {
            is Parsed.Valid -> stepOf(elements.value)
            is Parsed.Invalid -> elements
        }
    }

    private fun stepOf(elements: List<GlobElement>): Parsed<GlobStep, GlobProblem> {
        val literals = elements.map { element -> (element as? GlobElement.Single)?.literal }
        val isWildcard = literals.any { literal -> literal == null }
        if (isWildcard) return Parsed.Valid(GlobStep.Wildcard(SegmentAutomaton.of(elements)))
        val name = literals.filterNotNull().joinToString(separator = "") { codePoint -> CodePoints.text(codePoint) }
        return Parsed.Invalid(GlobProblem.InvalidSegment).takeUnless { Names.isName(name) }
            ?: Parsed.Valid(GlobStep.Literal(name))
    }
}
