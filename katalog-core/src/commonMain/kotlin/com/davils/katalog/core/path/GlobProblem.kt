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
 * Why a pattern is no [Glob].
 *
 * @since 1.0.0
 */
public enum class GlobProblem {
    /**
     * The pattern has no segment.
     *
     * @since 1.0.0
     */
    Empty,

    /**
     * The pattern is longer than [FileSystemLimits.MAX_GLOB_LENGTH].
     *
     * @since 1.0.0
     */
    TooLong,

    /**
     * The pattern has more segments than [FileSystemLimits.MAX_DEPTH].
     *
     * @since 1.0.0
     */
    TooDeep,

    /**
     * The pattern has more `**` segments than [FileSystemLimits.MAX_GLOB_ANY_DEPTH].
     *
     * @since 1.0.0
     */
    TooManyAnyDepth,

    /**
     * The pattern ends with a `\` that escapes nothing.
     *
     * @since 1.0.0
     */
    DanglingEscape,

    /**
     * A `[` has no `]`, or a class such as `[]` or `[!]` holds no character.
     *
     * @since 1.0.0
     */
    InvalidClass,

    /**
     * A range of a class, such as `[z-a]`, ends before it starts.
     *
     * @since 1.0.0
     */
    InvalidRange,

    /**
     * A `{` has no `}`, a `}` has no `{`, or a group lies inside another group.
     *
     * @since 1.0.0
     */
    UnbalancedGroup,

    /**
     * A segment without wildcards is no valid name, such as `.` or `..`.
     *
     * @since 1.0.0
     */
    InvalidSegment,
}
