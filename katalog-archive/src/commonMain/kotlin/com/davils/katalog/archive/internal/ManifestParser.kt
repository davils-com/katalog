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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.archive.internal

import com.davils.katalog.archive.JarManifest
import com.davils.katalog.archive.ZipLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap

internal object ManifestParser {
    private const val NAME: String = "name"
    private const val SEPARATOR: Char = ':'
    private const val CONTINUATION: Char = ' '
    private const val CARRIAGE_RETURN: Char = '\r'
    private const val LINE_FEED: Char = '\n'
    private const val MAX_ATTRIBUTE_NAME_LENGTH: Int = 70
    private const val PAIR_LENGTH: Int = 2
    private const val ASCII_LIMIT: Int = 128
    private const val NAME_PUNCTUATION: String = "-_"

    fun parse(text: String, limits: ZipLimits): JarManifest {
        require(text.length <= limits.maxManifestLength) {
            "The manifest is longer than ${limits.maxManifestLength} UTF-16 code units"
        }
        val sections = sectionsOf(unfolded(linesOf(text)))
        require(sections.size <= limits.maxManifestSections) {
            "The manifest has more than ${limits.maxManifestSections} sections"
        }
        val parsed = sections.map { lines -> attributesOf(lines, limits.maxManifestAttributes) }
        val named = OrderedMap<String, OrderedMap<String, Pair<String, String>>>()
        parsed.drop(1).forEach { section -> merge(named, section) }
        val main = parsed.first()
        return JarManifest(
            mainAttributes = plain(main),
            sections = named.entries.associate { [key, attributes] ->
                key to plain(attributes)
            },
        )
    }

    private fun linesOf(text: String): List<String> {
        val lines = mutableListOf<String>()
        var start = 0
        var index = 0
        while (index < text.length) {
            val character = text[index]
            val isBreak = character == CARRIAGE_RETURN || character == LINE_FEED
            val isPair = character == CARRIAGE_RETURN && text.getOrNull(index + 1) == LINE_FEED
            if (isBreak) lines += text.substring(startIndex = start, endIndex = index)
            index += PAIR_LENGTH.takeIf { isPair } ?: 1
            if (isBreak) start = index
        }
        lines += text.substring(start)
        return lines
    }

    private fun unfolded(lines: List<String>): List<String> {
        val logical = mutableListOf<StringBuilder>()
        lines.forEach { line ->
            val previous = logical.lastOrNull()?.takeIf { line.startsWith(CONTINUATION) }
            if (previous == null) logical += StringBuilder(line)
            previous?.append(line, 1, line.length)
        }
        return logical.map(StringBuilder::toString)
    }

    private fun sectionsOf(lines: List<String>): List<List<String>> {
        val sections = mutableListOf<List<String>>()
        val current = mutableListOf<String>()
        lines.forEach { line ->
            val isEnd = line.isEmpty() && current.isNotEmpty()
            if (isEnd) sections += current.toList()
            if (isEnd) current.clear()
            if (line.isNotEmpty()) current += line
        }
        if (current.isNotEmpty() || sections.isEmpty()) sections += current.toList()
        return sections
    }

    private fun attributesOf(lines: List<String>, maxAttributes: Int): OrderedMap<String, Pair<String, String>> {
        val attributes = OrderedMap<String, Pair<String, String>>()
        lines.mapNotNull(::attributeOf).forEach { [name, value] ->
            val key = name.lowercase()
            val spelling = attributes.getOrPut(key) { name to value }.first
            attributes[key] = spelling to value
            require(
                attributes.size <= maxAttributes,
            ) { "A section of the manifest has more than $maxAttributes attributes" }
        }
        return attributes
    }

    private fun merge(
        named: OrderedMap<String, OrderedMap<String, Pair<String, String>>>,
        section: OrderedMap<String, Pair<String, String>>,
    ) {
        val declared = section[NAME] ?: return
        val target = named.getOrPut(declared.second) { OrderedMap() }
        section.entries.filter { [key, _] -> key != NAME }.forEach { [key, attribute] ->
            val spelling = target.getOrPut(key) { attribute }.first
            target[key] = spelling to attribute.second
        }
    }

    private fun attributeOf(line: String): Pair<String, String>? {
        val separator = line.indexOf(SEPARATOR)
        val name = line.substring(startIndex = 0, endIndex = separator.coerceAtLeast(0))
        val isValid = name.length in 1..MAX_ATTRIBUTE_NAME_LENGTH && name.all(::isNameCharacter)
        return (name to line.substring(separator + 1).trim()).takeIf { isValid }
    }

    private fun isNameCharacter(character: Char): Boolean =
        character.code < ASCII_LIMIT && (character.isLetterOrDigit() || character in NAME_PUNCTUATION)

    private fun plain(attributes: OrderedMap<String, Pair<String, String>>): Map<String, String> =
        attributes.entries.associate { [_, attribute] -> attribute }
}
