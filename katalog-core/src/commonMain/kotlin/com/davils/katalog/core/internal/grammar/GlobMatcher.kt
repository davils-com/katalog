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

internal object GlobMatcher {
    fun matches(steps: List<GlobStep>, segments: List<String>): Boolean {
        var active = closed(BooleanArray(steps.size + 1).also { initial -> initial[0] = true }, steps)
        var index = 0
        while (index < segments.size && active.any { isActive -> isActive }) {
            active = closed(advanced(steps, active, segments[index]), steps)
            index++
        }
        return active[steps.size]
    }

    private fun advanced(steps: List<GlobStep>, active: BooleanArray, segment: String): BooleanArray {
        val next = BooleanArray(steps.size + 1)
        steps.forEachIndexed { position, step ->
            val isActive = active[position]
            if (isActive && step is GlobStep.AnyDepth) next[position] = true
            if (isActive && matchesSegment(step, segment)) next[position + 1] = true
        }
        return next
    }

    private fun closed(active: BooleanArray, steps: List<GlobStep>): BooleanArray {
        steps.forEachIndexed { position, step ->
            if (active[position] && step is GlobStep.AnyDepth) active[position + 1] = true
        }
        return active
    }

    private fun matchesSegment(step: GlobStep, segment: String): Boolean = when (step) {
        GlobStep.AnyDepth -> false
        is GlobStep.Literal -> step.name == segment
        is GlobStep.Wildcard -> step.automaton.matches(segment)
    }
}
