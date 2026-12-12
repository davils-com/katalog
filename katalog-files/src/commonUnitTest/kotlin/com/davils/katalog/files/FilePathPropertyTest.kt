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

package com.davils.katalog.files

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val MAX_NAMES: Int = 8
private const val MAX_HOSTILE: Int = 40

private val names: List<String> = listOf(
    "a", "b", "docs", ".", "..", "\u00E9t\u00E9", "a b", "x.txt", "%41", "\uD83D\uDE00", "--", "_~",
)

private val roots: Map<PathStyle, List<String>> = mapOf(
    PathStyle.Posix to listOf("", "/"),
    PathStyle.Windows to listOf("", """C:\""", "d:", """\""", """\\server\share\""", """\\?\E:\"""),
)

private val hostileCharacters: List<Char> = listOf(
    '/', '\\', ':', '.', ' ', '?', '*', '<', '\u0000', '\u0001', '\uD800', '\uDC00', 'C', 'a', '%', '\u202E',
)

private val styles: Arb<PathStyle> = Arb.enum<PathStyle>()

private val paths: Arb<FilePath> = Arb.bind(styles, Arb.list(Arb.element(names), 0..MAX_NAMES)) { style, chosen ->
    val root = roots.getValue(style).first()
    FilePath.parse(root + chosen.joinToString(style.separator.toString()), style)
}

private val rootedPaths: Arb<FilePath> = Arb.bind(
    styles,
    Arb.list(Arb.element(names), 0..MAX_NAMES),
    Arb.element(0, 1, 2, 3, 4, 5),
) { style, chosen, index ->
    val candidates = roots.getValue(style)
    val root = candidates[index % candidates.size]
    FilePath.parse(root + chosen.joinToString(style.separator.toString()), style)
}

private val absolutePairs: Arb<Pair<FilePath, FilePath>> = Arb.bind(
    styles,
    Arb.list(Arb.element(names), 0..MAX_NAMES),
    Arb.list(Arb.element(names), 0..MAX_NAMES),
) { style, first, second ->
    absoluteOf(style, first) to absoluteOf(style, second)
}

private val absolutePaths: Arb<FilePath> = absolutePairs.map { pair -> pair.first }

private val hostileTexts: Arb<String> =
    Arb.list(Arb.element(hostileCharacters), 0..MAX_HOSTILE).map { chosen -> chosen.joinToString("") }

class FilePathPropertyTest : FunSpec({
    test("parsing the text of a path gives the same path") {
        checkAll(rootedPaths) { path ->
            FilePath.parse(path.toString(), path.style) shouldBe path
        }
    }

    test("normalising is idempotent and leaves no current directory") {
        checkAll(rootedPaths) { path ->
            val normalized = path.normalized()

            normalized.normalized() shouldBe normalized
            normalized.names.contains(".") shouldBe false
        }
    }

    test("resolving the relativised path reaches the normalised target") {
        checkAll(absolutePairs) { [base, target] ->
            val way = target.relativeTo(base)
            val reached = base.normalized().resolve(way)

            reached.normalized() shouldBe target.normalized()
        }
    }

    test("a URI reads back to the path it was written from") {
        checkAll(absolutePaths) { path ->
            FilePath.fromUri(path.toUri(), path.style) shouldBe path
        }
    }

    test("a path starts with each of its parents") {
        checkAll(paths) { path ->
            generateSequence(path.parent) { parent -> parent.parent }.forEach { parent ->
                path.startsWith(parent) shouldBe true
            }
        }
    }

    test("a hostile text either parses to a path that parses back or names its problem") {
        checkAll(styles, hostileTexts) { style, text ->
            val path = FilePath.parseOrNull(text, style)
            val problem = FilePath.problemOf(text, style)

            (path == null) shouldBe (problem != null)
            path?.let { parsed -> FilePath.parse(parsed.toString(), style) shouldBe parsed }
        }
    }

    test("a hostile URI never breaks the reader") {
        checkAll(styles, Arb.string(0..MAX_HOSTILE)) { style, text ->
            FilePath.fromUriOrNull("file:///$text", style)?.let { path -> path.isAbsolute shouldBe true }
        }
    }
})

private fun absoluteOf(style: PathStyle, chosen: List<String>): FilePath {
    val root = when (style) {
        PathStyle.Posix -> "/"
        PathStyle.Windows -> """\\server\share\"""
    }
    return FilePath.parse(root + chosen.joinToString(style.separator.toString()), style)
}
