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

/**
 * The upper bounds that a [FilePath], the parsing of its texts and a [Glob] are held to.
 *
 * Every limit is checked before work that grows with the input; a text beyond a limit is refused, never truncated.
 * Raising a limit is a compatible change, lowering one a breaking change.
 *
 * @since 2.0.0
 */
public object FileLimits {
    /**
     * The longest text of a [FilePath] in UTF-16 code units, the limit of the long paths of Windows.
     *
     * @since 2.0.0
     */
    public const val MAX_PATH_LENGTH: Int = 32_767

    /**
     * The longest name of a [FilePath]: 255 UTF-8 bytes for [PathStyle.Posix] and 255 UTF-16 code units for
     * [PathStyle.Windows], the limit of every common file system.
     *
     * @since 2.0.0
     */
    public const val MAX_NAME_LENGTH: Int = 255

    /**
     * The longest `file:` URI that [FilePath.fromUri] reads, room for a path of [MAX_PATH_LENGTH] code units with
     * every byte escaped.
     *
     * @since 2.0.0
     */
    public const val MAX_URI_LENGTH: Int = 131_072

    /**
     * The longest pattern [glob] reads, in UTF-16 code units.
     *
     * @since 2.0.0
     */
    public const val MAX_GLOB_LENGTH: Int = 1_024

    /**
     * The most alternatives the braces of one pattern of [glob] expand to, such as the two of `{src,test}`.
     *
     * @since 2.0.0
     */
    public const val MAX_GLOB_ALTERNATIVES: Int = 64
}
