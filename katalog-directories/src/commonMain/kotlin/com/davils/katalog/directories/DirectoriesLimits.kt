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

package com.davils.katalog.directories

import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.PathStyle

/**
 * The upper bounds that a [HostPath] and the resolution of [StorageDirectories] are held to.
 *
 * Every limit is checked before work that grows with the input; a text beyond a limit is refused, never truncated.
 * Raising a limit is a compatible change, lowering one a breaking change.
 *
 * @since 1.0.0
 */
public object DirectoriesLimits {
    /**
     * The longest text of a [HostPath] in UTF-16 code units, the limit of the long paths of Windows.
     *
     * @since 1.0.0
     */
    public const val MAX_PATH_LENGTH: Int = FileLimits.MAX_PATH_LENGTH

    /**
     * The longest name of a [HostPath]: 255 UTF-8 bytes for [PathStyle.Posix] and 255 UTF-16 code units for
     * [PathStyle.Windows], the limit of every common file system.
     *
     * @since 1.0.0
     */
    public const val MAX_NAME_LENGTH: Int = FileLimits.MAX_NAME_LENGTH

    /**
     * The most paths one list variable, such as `XDG_CONFIG_DIRS`, contributes to a search; further paths are left
     * out and the variable is reported in [StorageDirectories.refusedVariables].
     *
     * @since 1.0.0
     */
    public const val MAX_SEARCH_PATHS: Int = 64

    /**
     * The longest name of an application or of its qualifier.
     *
     * @since 1.0.0
     */
    public const val MAX_APPLICATION_LENGTH: Int = 64
}
