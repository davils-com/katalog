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

import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem

/**
 * The way an operating system writes an absolute path: the separator between its names and the form of its root.
 *
 * @property separator the character between two names of a path, as the operating system writes it.
 * @since 1.0.0
 */
public enum class PathStyle(public val separator: Char) {
    /**
     * The paths of Linux, macOS, the BSDs and every other Unix: a root of `/` and names separated by `/`.
     *
     * @since 1.0.0
     */
    Posix(separator = '/'),

    /**
     * The paths of Windows: a drive such as `C:\` or a share such as `\\server\share\` as the root and names
     * separated by `\`; `/` is read as a separator as well.
     *
     * @since 1.0.0
     */
    Windows(separator = '\\'),
    ;

    /**
     * Holds the style of the operating system of the running program.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The style of the paths of the running program, derived once from [Host.current]: [Windows] on Windows,
         * [Posix] everywhere else, the browser included.
         *
         * @since 1.0.0
         */
        public val current: PathStyle by lazy { of(Host.current.system) }

        /**
         * Returns the style of the paths of [system]: [Windows] for [HostSystem.Windows], [Posix] for every other
         * system, an unknown one included.
         *
         * @param system the operating system whose paths are written.
         * @return the style of its paths.
         * @since 1.0.0
         */
        public fun of(system: HostSystem): PathStyle = when (system) {
            HostSystem.Windows -> Windows

            HostSystem.Linux,
            HostSystem.MacOs,
            HostSystem.Android,
            HostSystem.Ios,
            HostSystem.ChromeOs,
            HostSystem.FreeBsd,
            HostSystem.Unknown,
            -> Posix
        }
    }
}
