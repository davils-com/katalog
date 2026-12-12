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

internal object GlobMatcher {
    fun matches(segments: List<GlobSegment>, names: List<String>): Boolean {
        var current = BooleanArray(segments.size + 1)
        var next = BooleanArray(segments.size + 1)
        current[0] = true
        skipAnyNames(segments, current)
        for (name in names) {
            next.fill(element = false)
            segments.forEachIndexed { index, segment ->
                if (current[index]) advanced(segment = segment, name = name, index = index, next = next)
            }
            skipAnyNames(segments, next)
            val swapped = current
            current = next
            next = swapped
        }
        return current[segments.size]
    }

    private fun advanced(segment: GlobSegment, name: String, index: Int, next: BooleanArray) {
        when (segment) {
            GlobSegment.AnyNames -> next[index] = true
            is GlobSegment.Name -> if (nameMatches(segment.tokens, name)) next[index + 1] = true
        }
    }

    private fun skipAnyNames(segments: List<GlobSegment>, states: BooleanArray) {
        segments.forEachIndexed { index, segment ->
            if (states[index] && segment == GlobSegment.AnyNames) states[index + 1] = true
        }
    }

    private fun nameMatches(tokens: List<GlobToken>, name: String): Boolean {
        var current = BooleanArray(tokens.size + 1)
        var next = BooleanArray(tokens.size + 1)
        current[0] = true
        skipRuns(tokens, current)
        for (character in name) {
            next.fill(element = false)
            tokens.forEachIndexed { index, token ->
                if (current[index]) stepped(token = token, character = character, index = index, next = next)
            }
            skipRuns(tokens, next)
            val swapped = current
            current = next
            next = swapped
        }
        return current[tokens.size]
    }

    private fun stepped(token: GlobToken, character: Char, index: Int, next: BooleanArray) {
        when (token) {
            GlobToken.AnyRun -> next[index] = true
            GlobToken.AnyCharacter -> next[index + 1] = true
            is GlobToken.Literal -> if (token.character == character) next[index + 1] = true
            is GlobToken.Choice -> if (token.accepts(character)) next[index + 1] = true
        }
    }

    private fun skipRuns(tokens: List<GlobToken>, states: BooleanArray) {
        tokens.forEachIndexed { index, token ->
            if (states[index] && token == GlobToken.AnyRun) states[index + 1] = true
        }
    }
}
