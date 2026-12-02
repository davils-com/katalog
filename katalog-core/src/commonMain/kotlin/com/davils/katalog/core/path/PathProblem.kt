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

package com.davils.katalog.core.path

import com.davils.katalog.core.limit.FileSystemLimits

/**
 * Why a text is no [Path], no [RelativePath] or no single name of one.
 *
 * @since 1.0.0
 */
public enum class PathProblem {
    /**
     * The text of a path or of a name is empty.
     *
     * @since 1.0.0
     */
    Empty,

    /**
     * The text is longer than [FileSystemLimits.MAX_PATH_LENGTH].
     *
     * @since 1.0.0
     */
    TooLong,

    /**
     * The path has more names than [FileSystemLimits.MAX_DEPTH].
     *
     * @since 1.0.0
     */
    TooDeep,

    /**
     * The path has more layers than [FileSystemLimits.MAX_LAYERS].
     *
     * @since 1.0.0
     */
    TooManyLayers,

    /**
     * The text has no scheme followed by `://`.
     *
     * @since 1.0.0
     */
    MissingScheme,

    /**
     * The scheme is no lower-case ASCII letter followed by at most [FileSystemLimits.MAX_SCHEME_LENGTH] `- 1` letters,
     * digits, `+`, `-` or `.`.
     *
     * @since 1.0.0
     */
    InvalidScheme,

    /**
     * A name is `.` or `..` where a single name is expected.
     *
     * @since 1.0.0
     */
    DotName,

    /**
     * A `..` climbs above the root of its layer.
     *
     * @since 1.0.0
     */
    EscapesRoot,

    /**
     * A name holds a `/`, a control character or an unpaired surrogate.
     *
     * @since 1.0.0
     */
    InvalidCharacter,

    /**
     * A name ends with `!`, which would read as the start of an archive layer.
     *
     * @since 1.0.0
     */
    LayerMarker,

    /**
     * A name is longer than [FileSystemLimits.MAX_NAME_LENGTH].
     *
     * @since 1.0.0
     */
    NameTooLong,

    /**
     * An archive layer has no name of the archive before its `!/`.
     *
     * @since 1.0.0
     */
    EmptyLayer,

    /**
     * The root of a `file:` path names no drive such as `C:` and no share such as `//server/share`, or a POSIX path
     * starts with a name that would read as one.
     *
     * @since 1.0.0
     */
    InvalidRoot,
}
