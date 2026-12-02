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

import com.davils.katalog.core.path.GlobProblem

private const val ESCAPE: Char = '\\'
private const val STAR: Char = '*'
private const val QUESTION: Char = '?'
private const val CLASS_OPEN: Char = '['
private const val CLASS_CLOSE: Char = ']'
private const val NEGATION: Char = '!'
private const val RANGE: Char = '-'
private const val GROUP_OPEN: Char = '{'
private const val GROUP_CLOSE: Char = '}'
private const val ALTERNATIVE: Char = ','

internal class GlobLexer(private val segment: String) {
    private val top: MutableList<GlobElement> = mutableListOf()
    private val alternatives: MutableList<List<GlobElement>> = mutableListOf()
    private val group: MutableList<GlobElement> = mutableListOf()
    private var isInGroup: Boolean = false
    private var index: Int = 0
    private var problem: GlobProblem? = null
    private val handlers: Map<Char, () -> Unit> = mapOf(
        ESCAPE to ::escaped,
        STAR to { special(GlobElement.Star) },
        QUESTION to { special(GlobElement.Single(CharPredicate.AnyCharacter, literal = null)) },
        CLASS_OPEN to ::characterClass,
        GROUP_OPEN to ::groupOpened,
        GROUP_CLOSE to ::groupClosed,
        ALTERNATIVE to ::alternative,
    )

    fun elements(): Parsed<List<GlobElement>, GlobProblem> {
        while (index < segment.length && problem == null) consume()
        val found = problem ?: GlobProblem.UnbalancedGroup.takeIf { isInGroup }
        return found?.let { invalid -> Parsed.Invalid(invalid) } ?: Parsed.Valid(top.toList())
    }

    private fun consume() {
        val handler = handlers[segment[index]] ?: return literal(CodePoints.at(segment, index))
        handler()
    }

    private fun special(element: GlobElement) {
        append(element)
        index++
    }

    private fun append(element: GlobElement) {
        val target = group.takeIf { isInGroup } ?: top
        target += element
    }

    private fun escaped() {
        if (index == segment.lastIndex) {
            problem = GlobProblem.DanglingEscape
            return
        }
        index++
        literal(CodePoints.at(segment, index))
    }

    private fun literal(codePoint: Int) {
        append(GlobElement.Single(CharPredicate.Exact(codePoint), literal = codePoint))
        index += CodePoints.width(codePoint)
    }

    private fun alternative() {
        if (!isInGroup) return literal(ALTERNATIVE.code)
        alternatives += group.toList()
        group.clear()
        index++
    }

    private fun groupOpened() {
        if (isInGroup) problem = GlobProblem.UnbalancedGroup
        isInGroup = true
        alternatives.clear()
        group.clear()
        index++
    }

    private fun groupClosed() {
        if (!isInGroup) problem = GlobProblem.UnbalancedGroup
        alternatives += group.toList()
        top += GlobElement.Group(alternatives.toList())
        isInGroup = false
        group.clear()
        alternatives.clear()
        index++
    }

    private fun characterClass() {
        when (val parsed = ClassParser(segment, index + 1).parse()) {
            is ClassParser.Parsing.Done -> {
                append(GlobElement.Single(parsed.predicate, literal = null))
                index = parsed.end
            }

            is ClassParser.Parsing.Failed -> {
                problem = parsed.problem
            }
        }
    }

    private class ClassParser(private val segment: String, private var index: Int) {
        private val bounds: MutableList<Int> = mutableListOf()

        fun parse(): Parsing {
            val isNegated = segment.getOrNull(index) == NEGATION
            if (isNegated) index++
            var problem: GlobProblem? = null
            while (problem == null && index < segment.length && segment[index] != CLASS_CLOSE) {
                problem = member()
            }
            val found = problem ?: GlobProblem.InvalidClass.takeIf { index >= segment.length || bounds.isEmpty() }
            if (found != null) return Parsing.Failed(found)
            return Parsing.Done(CharPredicate.Ranges(bounds.toIntArray(), isNegated), index + 1)
        }

        private fun member(): GlobProblem? {
            val first = next()
            val last = first?.let { start -> rangeEnd(start) }
            if (first == null || last == null) return GlobProblem.DanglingEscape
            return bounded(first, last)
        }

        private fun rangeEnd(first: Int): Int? {
            val after = segment.getOrNull(index + 1)
            val isRange = segment.getOrNull(index) == RANGE && after != null && after != CLASS_CLOSE
            if (!isRange) return first
            index++
            return next()
        }

        private fun bounded(first: Int, last: Int): GlobProblem? {
            if (last < first) return GlobProblem.InvalidRange
            bounds += first
            bounds += last
            return null
        }

        private fun next(): Int? {
            if (segment[index] == ESCAPE) index++
            if (index >= segment.length) return null
            val codePoint = CodePoints.at(segment, index)
            index += CodePoints.width(codePoint)
            return codePoint
        }

        sealed interface Parsing {
            class Done(val predicate: CharPredicate, val end: Int) : Parsing

            class Failed(val problem: GlobProblem) : Parsing
        }
    }
}
