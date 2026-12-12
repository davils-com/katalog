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

private const val ESCAPE: Char = '\\'
private const val SEPARATOR: Char = '/'
private const val OPEN_BRACE: Char = '{'
private const val CLOSE_BRACE: Char = '}'
private const val COMMA: Char = ','
private const val STAR: Char = '*'
private const val QUESTION: Char = '?'
private const val OPEN_CLASS: Char = '['
private const val CLOSE_CLASS: Char = ']'
private const val RANGE: Char = '-'
private const val ANY_NAMES: String = "**"
private const val NEGATIONS: String = "!^"
private const val LENGTH_MESSAGE: String =
    "A glob holds between 1 and ${FileLimits.MAX_GLOB_LENGTH} characters"
private const val EMPTY_NAME_MESSAGE: String =
    "A glob holds no empty name, such as a leading, a trailing or a doubled /"
private const val BRACE_MESSAGE: String = "A brace of a glob is not closed or holds another brace"
private const val ALTERNATIVES_MESSAGE: String =
    "A glob expands to at most ${FileLimits.MAX_GLOB_ALTERNATIVES} alternatives"
private const val ESCAPE_MESSAGE: String = "A glob ends with an escape that escapes nothing"
private const val CLASS_MESSAGE: String = "A character class of a glob is not closed or holds a range backwards"

internal object GlobSyntax {
    private val wildcards: Map<Char, GlobToken> = mapOf(STAR to GlobToken.AnyRun, QUESTION to GlobToken.AnyCharacter)

    fun parsed(pattern: String): List<List<GlobSegment>> {
        require(pattern.isNotEmpty() && pattern.length <= FileLimits.MAX_GLOB_LENGTH) { LENGTH_MESSAGE }
        return expanded(pattern).map(::segmentsOf)
    }

    private fun expanded(pattern: String): List<String> {
        var results = listOf("")
        var index = 0
        while (index < pattern.length) {
            val [alternatives, end] = groupAt(pattern, index)
            results = combined(results, alternatives)
            index = end
        }
        return results
    }

    private fun groupAt(pattern: String, start: Int): Pair<List<String>, Int> {
        if (pattern[start] == OPEN_BRACE) return bracesAt(pattern, start)
        val text = StringBuilder()
        var index = start
        while (index < pattern.length && pattern[index] != OPEN_BRACE) {
            val width = escapedWidth(pattern, index)
            text.append(pattern, index, index + width)
            index += width
        }
        return listOf(text.toString()) to index
    }

    private fun bracesAt(pattern: String, start: Int): Pair<List<String>, Int> {
        val alternatives = ArrayList<String>()
        val current = StringBuilder()
        var index = start + 1
        var isClosed = false
        while (index < pattern.length && !isClosed) {
            val character = pattern[index]
            require(character != OPEN_BRACE) { BRACE_MESSAGE }
            val width = escapedWidth(pattern, index)
            val isBoundary = character == COMMA || character == CLOSE_BRACE
            if (isBoundary) alternatives.add(current.toString())
            if (isBoundary) current.clear()
            if (!isBoundary) current.append(pattern, index, index + width)
            isClosed = character == CLOSE_BRACE
            index += width
        }
        require(isClosed) { BRACE_MESSAGE }
        return alternatives to index
    }

    private fun combined(results: List<String>, alternatives: List<String>): List<String> {
        val count = results.size.toLong() * alternatives.size
        require(count <= FileLimits.MAX_GLOB_ALTERNATIVES) { ALTERNATIVES_MESSAGE }
        return results.flatMap { prefix -> alternatives.map { alternative -> prefix + alternative } }
    }

    private fun escapedWidth(pattern: String, index: Int): Int {
        val isEscape = pattern[index] == ESCAPE
        require(!isEscape || index + 1 < pattern.length) { ESCAPE_MESSAGE }
        return 2.takeIf { isEscape } ?: 1
    }

    private fun segmentsOf(alternative: String): List<GlobSegment> {
        val parts = ArrayList<String>()
        val current = StringBuilder()
        var index = 0
        while (index < alternative.length) {
            val width = escapedWidth(alternative, index)
            val isSeparator = alternative[index] == SEPARATOR
            if (isSeparator) parts.add(current.toString())
            if (isSeparator) current.clear()
            if (!isSeparator) current.append(alternative, index, index + width)
            index += width
        }
        parts.add(current.toString())
        require(parts.none(String::isEmpty)) { EMPTY_NAME_MESSAGE }
        return parts.map(::segmentOf)
    }

    private fun segmentOf(part: String): GlobSegment {
        if (part == ANY_NAMES) return GlobSegment.AnyNames
        val tokens = ArrayList<GlobToken>()
        var index = 0
        while (index < part.length) {
            val [token, next] = tokenAt(part, index)
            val isRepeatedRun = token == GlobToken.AnyRun && tokens.lastOrNull() == GlobToken.AnyRun
            if (!isRepeatedRun) tokens.add(token)
            index = next
        }
        return GlobSegment.Name(tokens)
    }

    private fun tokenAt(part: String, index: Int): Pair<GlobToken, Int> {
        if (part[index] == OPEN_CLASS) return classAt(part, index)
        val [character, next] = characterAt(part, index)
        val isEscaped = next - index > 1
        val special = wildcards[character].takeUnless { isEscaped }
        return (special ?: GlobToken.Literal(character)) to next
    }

    private fun classAt(part: String, start: Int): Pair<GlobToken, Int> {
        var index = start + 1
        val isNegated = index < part.length && part[index] in NEGATIONS
        if (isNegated) index++
        val ranges = ArrayList<CharRange>()
        var isFirst = true
        while (index < part.length && (isFirst || part[index] != CLOSE_CLASS)) {
            val [low, afterLow] = characterAt(part, index)
            val isRange = afterLow + 1 < part.length && part[afterLow] == RANGE && part[afterLow + 1] != CLOSE_CLASS
            val [high, afterHigh] = when (isRange) {
                true -> characterAt(part, afterLow + 1)
                false -> low to afterLow
            }
            require(low <= high) { CLASS_MESSAGE }
            ranges.add(low..high)
            index = afterHigh
            isFirst = false
        }
        require(index < part.length) { CLASS_MESSAGE }
        return GlobToken.Choice(ranges = ranges, isNegated = isNegated) to index + 1
    }

    private fun characterAt(part: String, index: Int): Pair<Char, Int> {
        val isEscape = part[index] == ESCAPE
        if (isEscape) return part[index + 1] to index + 2
        return part[index] to index + 1
    }
}
