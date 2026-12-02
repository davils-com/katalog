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
import com.davils.katalog.core.path.PathProblem
import com.davils.katalog.core.path.Scheme

internal const val SCHEME_SEPARATOR: String = "://"
internal const val LAYER_SEPARATOR: String = "!/"

internal object PathGrammar {
    fun parse(text: String): Parsed<PathParts, PathProblem> {
        val sizeProblem = PathProblem.Empty.takeIf { text.isEmpty() }
            ?: PathProblem.TooLong.takeIf { text.length > FileSystemLimits.MAX_PATH_LENGTH }
        if (sizeProblem != null) return Parsed.Invalid(sizeProblem)
        return parseSized(text)
    }

    fun render(scheme: Scheme, layers: List<List<String>>): String {
        val builder = StringBuilder(scheme.value).append(SCHEME_SEPARATOR)
        layers.forEachIndexed { index, layer ->
            if (index > 0) builder.append(LAYER_SEPARATOR)
            builder.append(renderedLayer(scheme = scheme, layer = layer, isOuter = index == 0))
        }
        return builder.toString()
    }

    fun depthProblem(layers: List<List<String>>): PathProblem? {
        val depth = layers.sumOf { layer -> layer.size }
        return PathProblem.TooManyLayers.takeIf { layers.size > FileSystemLimits.MAX_LAYERS }
            ?: PathProblem.TooDeep.takeIf { depth > FileSystemLimits.MAX_DEPTH }
            ?: PathProblem.EmptyLayer.takeIf { layers.dropLast(1).any { layer -> layer.isEmpty() } }
    }

    private fun parseSized(text: String): Parsed<PathParts, PathProblem> {
        val separator = text.indexOf(SCHEME_SEPARATOR)
        val scheme = Scheme.ofOrNull(text.substring(startIndex = 0, endIndex = maxOf(a = separator, b = 0)))
        val problem = PathProblem.MissingScheme.takeIf { separator <= 0 } ?: PathProblem.InvalidScheme
        if (scheme == null) return Parsed.Invalid(problem)
        return layered(scheme, text.substring(separator + SCHEME_SEPARATOR.length))
    }

    private fun layered(scheme: Scheme, rest: String): Parsed<PathParts, PathProblem> {
        val texts = rest.split(LAYER_SEPARATOR, limit = FileSystemLimits.MAX_LAYERS + 1)
        if (texts.size > FileSystemLimits.MAX_LAYERS) return Parsed.Invalid(PathProblem.TooManyLayers)
        val layers = ArrayList<List<String>>(texts.size)
        var problem: PathProblem? = null
        texts.forEachIndexed { index, layerText ->
            val parsed = layerOf(scheme = scheme, text = layerText, isOuter = index == 0)
            parsed.valueOrNull()?.let { segments -> layers += segments }
            problem = problem ?: parsed.problemOrNull()
        }
        val found = problem ?: depthProblem(layers)
        return found?.let { invalid -> Parsed.Invalid(invalid) } ?: Parsed.Valid(PathParts(scheme, layers))
    }

    private fun layerOf(scheme: Scheme, text: String, isOuter: Boolean): Parsed<List<String>, PathProblem> {
        val isFileRoot = isOuter && scheme == Scheme.FILE
        if (isFileRoot) return FileRoots.parse(text)
        return Segments.normalise(text, emptyList())
    }

    private fun renderedLayer(scheme: Scheme, layer: List<String>, isOuter: Boolean): String {
        val isFileRoot = isOuter && scheme == Scheme.FILE
        if (isFileRoot) return FileRoots.render(layer)
        return layer.joinToString(SEPARATOR.toString())
    }
}
