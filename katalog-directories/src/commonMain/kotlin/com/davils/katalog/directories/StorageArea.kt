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

/**
 * A kind of data an application keeps, each in a directory of its own that the operating system names.
 *
 * The directories every user shares, listed by [StorageDirectories.systemPaths], are on Unix `$XDG_CONFIG_DIRS`
 * (`/etc/xdg`), `$XDG_DATA_DIRS` (`/usr/local/share`, `/usr/share`), `/var/cache`, `/var/lib`, `/var/log` and `/run`,
 * on macOS `/Library/Application Support/<app>/<area>`, `/Library/Caches`, `/Library/Logs` and `/var/run`, and on
 * Windows `%PROGRAMDATA%\<app>\<area>`, which has no shared runtime directory.
 *
 * @property identifier the stable name of the area, also the name of its folder below a portable root.
 * @since 1.0.0
 */
public enum class StorageArea(public val identifier: String) {
    /**
     * What a user or an administrator configures: `$XDG_CONFIG_HOME/<app>`,
     * `~/Library/Application Support/<app>/config` or `%APPDATA%\<app>\config`.
     *
     * @since 1.0.0
     */
    Config(identifier = "config"),

    /**
     * What the application keeps and the user would miss: `$XDG_DATA_HOME/<app>`,
     * `~/Library/Application Support/<app>/data` or `%APPDATA%\<app>\data`.
     *
     * @since 1.0.0
     */
    Data(identifier = "data"),

    /**
     * What the application can compute again: `$XDG_CACHE_HOME/<app>`, `~/Library/Caches/<app>` or
     * `%LOCALAPPDATA%\<app>\cache`.
     *
     * @since 1.0.0
     */
    Cache(identifier = "cache"),

    /**
     * What survives a restart but is not worth keeping elsewhere, such as recent files or the layout of windows:
     * `$XDG_STATE_HOME/<app>`, `~/Library/Application Support/<app>/state` or `%LOCALAPPDATA%\<app>\state`.
     *
     * @since 1.0.0
     */
    State(identifier = "state"),

    /**
     * The logs of the application: `$XDG_STATE_HOME/<app>/logs`, `~/Library/Logs/<app>` or
     * `%LOCALAPPDATA%\<app>\logs`.
     *
     * @since 1.0.0
     */
    Logs(identifier = "logs"),

    /**
     * What lives only as long as the session, such as sockets and lock files: `$XDG_RUNTIME_DIR/<app>`, `$TMPDIR/<app>`
     * or `%TEMP%\<app>`. Without `XDG_RUNTIME_DIR` it falls back to `runtime` below the state area, never to a
     * shared temporary directory where another user could take the name first.
     *
     * @since 1.0.0
     */
    Runtime(identifier = "runtime"),
    ;

    override fun toString(): String = identifier
}
