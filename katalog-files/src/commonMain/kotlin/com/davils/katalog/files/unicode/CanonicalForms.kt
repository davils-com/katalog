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

private const val SUPPLEMENTARY_BASE: Int = 0x10000
private const val SURROGATE_SHIFT: Int = 10
private const val HIGH_SURROGATE_BASE: Int = 0xD800
private const val LOW_SURROGATE_BASE: Int = 0xDC00
private const val BLOCKED: Int = 256

internal fun decomposedCodePoints(text: String, tables: NormalizationData): CodePoints {
    val codePoints = CodePoints(text.length)
    var index = 0
    while (index < text.length) {
        val char = text[index]
        val next = text.getOrNull(index + 1)
        val isPair = char.isHighSurrogate() && next != null && next.isLowSurrogate()
        val codePoint = next.takeIf { isPair }?.let { low -> combined(char, low) } ?: char.code
        index += charCountOf(isPair)
        appendDecomposition(codePoint, codePoints, tables)
    }
    orderCanonically(codePoints, tables)
    return codePoints
}

internal fun composeInPlace(codePoints: CodePoints, tables: NormalizationData) {
    if (codePoints.size == 0) return
    var starterIndex = 0
    var starter = codePoints[0]
    var lastClass = tables.combiningClassOf(starter).takeIf { combiningClass -> combiningClass == 0 } ?: BLOCKED
    var written = 1
    for (index in 1 until codePoints.size) {
        val codePoint = codePoints[index]
        val combiningClass = tables.combiningClassOf(codePoint)
        val isReachable = lastClass < combiningClass || lastClass == 0
        val composite = compositeOf(first = starter, second = codePoint, tables = tables).takeIf { isReachable }
        if (composite != null) {
            codePoints[starterIndex] = composite
            starter = composite
            continue
        }
        val isStarter = combiningClass == 0
        starterIndex = written.takeIf { isStarter } ?: starterIndex
        starter = codePoint.takeIf { isStarter } ?: starter
        lastClass = combiningClass
        codePoints[written] = codePoint
        written += 1
    }
    codePoints.truncate(written)
}

private fun combined(high: Char, low: Char): Int =
    SUPPLEMENTARY_BASE + (high.code - HIGH_SURROGATE_BASE shl SURROGATE_SHIFT) + (low.code - LOW_SURROGATE_BASE)

private fun appendDecomposition(codePoint: Int, target: CodePoints, tables: NormalizationData) {
    if (isHangulSyllable(codePoint)) {
        appendHangulDecomposition(codePoint, target)
        return
    }
    val decomposition = tables.decompositionOf(codePoint)
    if (decomposition == null) target.add(codePoint)
    decomposition?.let { parts -> target.addAll(parts) }
}

private fun orderCanonically(codePoints: CodePoints, tables: NormalizationData) {
    for (index in 1 until codePoints.size) {
        val codePoint = codePoints[index]
        val combiningClass = tables.combiningClassOf(codePoint)
        var position = index
        while (combiningClass > 0 && position > 0 && isAfter(codePoints[position - 1], combiningClass, tables)) {
            codePoints[position] = codePoints[position - 1]
            position -= 1
        }
        codePoints[position] = codePoint
    }
}

private fun charCountOf(isPair: Boolean): Int = when (isPair) {
    true -> 2
    false -> 1
}

private fun isAfter(codePoint: Int, combiningClass: Int, tables: NormalizationData): Boolean =
    tables.combiningClassOf(codePoint) > combiningClass

private fun compositeOf(first: Int, second: Int, tables: NormalizationData): Int? =
    hangulCompositionOf(first, second) ?: tables.compositionOf(first, second)
