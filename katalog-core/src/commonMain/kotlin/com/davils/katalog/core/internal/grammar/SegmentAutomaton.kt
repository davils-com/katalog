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

internal class SegmentAutomaton private constructor(
    private val predicates: List<CharPredicate?>,
    private val firsts: IntArray,
    private val seconds: IntArray,
    private val start: Int,
) {
    private val size: Int get() = predicates.size

    fun matches(name: String): Boolean {
        var current = BooleanArray(size)
        close(start, current)
        var index = 0
        var isAlive = true
        while (index < name.length && isAlive) {
            val codePoint = CodePoints.at(name, index)
            current = advanced(current, codePoint)
            isAlive = current.any { isActive -> isActive }
            index += CodePoints.width(codePoint)
        }
        return current[ACCEPT]
    }

    private fun advanced(current: BooleanArray, codePoint: Int): BooleanArray {
        val next = BooleanArray(size)
        for (state in 0 until size) {
            val predicate = predicates[state]
            val isTaken = current[state] && predicate != null && predicate.accepts(codePoint)
            if (isTaken) close(firsts[state], next)
        }
        return next
    }

    private fun close(state: Int, active: BooleanArray) {
        val pending = ArrayDeque<Int>()
        pending.addLast(state)
        while (pending.isNotEmpty()) {
            val next = pending.removeLast()
            val isSplit = !active[next] && predicates[next] == null && next != ACCEPT
            active[next] = true
            if (isSplit) {
                pending.addLast(firsts[next])
                pending.addLast(seconds[next])
            }
        }
    }

    private class Construction {
        val predicates: MutableList<CharPredicate?> = mutableListOf(null)
        val firsts: MutableList<Int> = mutableListOf(ACCEPT)
        val seconds: MutableList<Int> = mutableListOf(ACCEPT)

        fun sequence(elements: List<GlobElement>, follow: Int): Int =
            elements.asReversed().fold(follow) { next, element -> element(element, next) }

        private fun element(element: GlobElement, follow: Int): Int = when (element) {
            is GlobElement.Single -> state(element.predicate, first = follow, second = follow)
            GlobElement.Star -> star(follow)
            is GlobElement.Group -> group(element, follow)
        }

        private fun star(follow: Int): Int {
            val split = state(predicate = null, first = ACCEPT, second = follow)
            val loop = state(CharPredicate.AnyCharacter, first = split, second = split)
            firsts[split] = loop
            return split
        }

        private fun group(group: GlobElement.Group, follow: Int): Int {
            val starts = group.alternatives.map { alternative -> sequence(alternative, follow) }
            val leading = starts.dropLast(1)
            return leading.asReversed().fold(starts.last()) { rest, alternative ->
                state(predicate = null, first = alternative, second = rest)
            }
        }

        private fun state(predicate: CharPredicate?, first: Int, second: Int): Int {
            predicates += predicate
            firsts += first
            seconds += second
            return predicates.lastIndex
        }
    }

    companion object {
        private const val ACCEPT: Int = 0

        fun of(elements: List<GlobElement>): SegmentAutomaton {
            val construction = Construction()
            val start = construction.sequence(elements, ACCEPT)
            return SegmentAutomaton(
                predicates = construction.predicates.toList(),
                firsts = construction.firsts.toIntArray(),
                seconds = construction.seconds.toIntArray(),
                start = start,
            )
        }
    }
}
