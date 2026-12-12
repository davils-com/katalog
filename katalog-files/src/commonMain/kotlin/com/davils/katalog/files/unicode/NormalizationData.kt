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

package com.davils.katalog.files.unicode

private const val HEX_RADIX: Int = 16
private const val ENTRY_SEPARATOR: Char = ' '
private const val CLASS_SEPARATOR: Char = ':'
private const val RANGE_SEPARATOR: Char = '-'
private const val MAPPING_SEPARATOR: Char = '>'
private const val PART_SEPARATOR: Char = '.'
private const val PAIR_SEPARATOR: Char = '+'
private const val FIRST_COMBINING: Int = 0x0300
private const val PAIR_SHIFT: Int = 21

internal class NormalizationData {
    private val classStarts: IntArray
    private val classEnds: IntArray
    private val classes: IntArray
    private val decompositions: Map<Int, IntArray>
    private val compositions: Map<Long, Int>

    init {
        val runs = COMBINING_CLASS_RUNS.split(ENTRY_SEPARATOR)
        classStarts = IntArray(runs.size) { index -> startOf(runs[index]) }
        classEnds = IntArray(runs.size) { index -> endOf(runs[index]) }
        classes = IntArray(runs.size) { index -> runs[index].substringAfter(CLASS_SEPARATOR).toInt() }
        decompositions = CANONICAL_DECOMPOSITIONS.split(ENTRY_SEPARATOR).associate { entry -> decompositionOf(entry) }
        compositions = CANONICAL_COMPOSITIONS.split(ENTRY_SEPARATOR).associate { entry -> compositionOf(entry) }
    }

    fun combiningClassOf(codePoint: Int): Int {
        val index = runIndexOf(codePoint)
        val isInRun = codePoint >= FIRST_COMBINING && index >= 0 && codePoint <= classEnds[index]
        return when (isInRun) {
            true -> classes[index]
            false -> 0
        }
    }

    fun decompositionOf(codePoint: Int): IntArray? = decompositions[codePoint]

    fun compositionOf(first: Int, second: Int): Int? = compositions[pairKey(first, second)]

    private fun runIndexOf(codePoint: Int): Int {
        var low = 0
        var high = classStarts.lastIndex
        var found = -1
        while (low <= high) {
            val middle = low + high ushr 1
            val isAtOrAfter = codePoint >= classStarts[middle]
            found = middle.takeIf { isAtOrAfter } ?: found
            low = (middle + 1).takeIf { isAtOrAfter } ?: low
            high = high.takeIf { isAtOrAfter } ?: middle.dec()
        }
        return found
    }

    private fun startOf(run: String): Int {
        val range = run.substringBefore(CLASS_SEPARATOR)
        return range.substringBefore(RANGE_SEPARATOR).toInt(HEX_RADIX)
    }

    private fun endOf(run: String): Int {
        val range = run.substringBefore(CLASS_SEPARATOR)
        return range.substringAfter(RANGE_SEPARATOR).toInt(HEX_RADIX)
    }

    private fun decompositionOf(entry: String): Pair<Int, IntArray> {
        val source = entry.substringBefore(MAPPING_SEPARATOR).toInt(HEX_RADIX)
        val parts = entry.substringAfter(MAPPING_SEPARATOR).split(PART_SEPARATOR)
        return source to IntArray(parts.size) { index -> parts[index].toInt(HEX_RADIX) }
    }

    private fun compositionOf(entry: String): Pair<Long, Int> {
        val pair = entry.substringBefore(MAPPING_SEPARATOR)
        val first = pair.substringBefore(PAIR_SEPARATOR).toInt(HEX_RADIX)
        val second = pair.substringAfter(PAIR_SEPARATOR).toInt(HEX_RADIX)
        return pairKey(first, second) to entry.substringAfter(MAPPING_SEPARATOR).toInt(HEX_RADIX)
    }

    private fun pairKey(first: Int, second: Int): Long = first.toLong() shl PAIR_SHIFT or second.toLong()
}
