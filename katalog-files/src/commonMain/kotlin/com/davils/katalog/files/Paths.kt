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

import com.davils.katalog.files.internal.path.GlobSyntax

/**
 * Reads [pattern] as a [Glob], such as `*.yaml`, `{main,test}` or `report-[0-9]?.txt`.
 *
 * @param pattern the pattern, at most [FileLimits.MAX_GLOB_LENGTH] characters, with at most
 * [FileLimits.MAX_GLOB_ALTERNATIVES] alternatives once its braces are expanded.
 * @return the glob.
 * @throws IllegalArgumentException if the pattern is empty or too long, holds an empty name such as a leading `/`, an
 * unclosed or nested brace, an unclosed character class, a backward range or a trailing `\`, or expands to too many
 * alternatives; the message never shows the pattern.
 * @since 2.0.0
 */
public fun glob(pattern: String): Glob = Glob(pattern = pattern, alternatives = GlobSyntax.parsed(pattern))

/**
 * Joins [first] and [more] with the separator of the running program and parses the result as a path of the running
 * program, such as `path("/srv", "data", "2026")`.
 *
 * @param first the first part of the path.
 * @param more the further parts, each one or more names.
 * @return the parsed path.
 * @throws IllegalArgumentException if the joined text is no path of the running program.
 * @since 2.0.0
 */
public fun path(first: String, vararg more: String): FilePath {
    val style = PathStyle.current
    val parts = listOf(first) + more
    return FilePath.parse(parts.joinToString(separator = style.separator.toString()), style)
}

/**
 * Parses this text as a path of [style], such as `"C:\\data".toFilePath(PathStyle.Windows)`.
 *
 * @param style the style the path is written in; the style of the running program by default.
 * @return the parsed path.
 * @throws IllegalArgumentException if the text is no path of [style].
 * @since 2.0.0
 */
public fun String.toFilePath(style: PathStyle = PathStyle.current): FilePath = FilePath.parse(this, style)
