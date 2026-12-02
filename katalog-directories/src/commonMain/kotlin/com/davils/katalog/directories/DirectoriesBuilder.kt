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

import com.davils.knot.environment.Environment
import com.davils.knot.platform.Host
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares the application whose [StorageDirectories] are resolved and where its directories may differ from the
 * conventions of the operating system.
 *
 * A builder is used once, inside [directories], and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class DirectoriesBuilder internal constructor() : ValidatingBuilder<DirectoriesConfiguration>() {
    private val overrides: MutableMap<StorageArea, HostPath> = mutableMapOf()
    private val duplicates: MutableSet<StorageArea> = mutableSetOf()

    /**
     * The name of the application, a lower-case kebab name such as `inventory` of at most
     * [DirectoriesLimits.MAX_APPLICATION_LENGTH] characters; required.
     *
     * @since 1.0.0
     */
    public var application: String = ""

    /**
     * What tells installations of one application apart, such as `preview`, appended to the [application] as
     * `inventory-preview`; `null` by default. It follows the rules of the application name.
     *
     * @since 1.0.0
     */
    public var qualifier: String? = null

    /**
     * The root of a portable installation, or `null` for the directories of the operating system. With a root, every
     * area of the user lies in `<root>/<area>`, such as `<root>/config`, and there are no shared directories.
     *
     * @since 1.0.0
     */
    public var portableRoot: HostPath? = null

    /**
     * The environment the variables such as `XDG_CONFIG_HOME`, `APPDATA` and `HOME` are read from;
     * [Environment.SYSTEM] by default. A test hands an environment declared with `environment { }`.
     *
     * @since 1.0.0
     */
    public var environment: Environment = Environment.SYSTEM

    /**
     * The host whose conventions apply; [Host.current] by default. A test hands a host detected from a probe.
     *
     * @since 1.0.0
     */
    public var host: Host = Host.current

    /**
     * The home directory of the user as the runtime reports it, such as the system property `user.home` of the JVM,
     * or `null` to fall back to `HOME` on Unix and `USERPROFILE` on Windows. Only an absolute path of the system is
     * taken.
     *
     * @since 1.0.0
     */
    public var home: String? = observedHome()

    /**
     * The temporary directory of the user as the runtime reports it, such as `java.io.tmpdir` of the JVM, used for
     * [StorageArea.Runtime] on macOS and Windows when `TMPDIR` or `TEMP` is not set; `null` if unknown.
     *
     * @since 1.0.0
     */
    public var temporaryDirectory: String? = observedTemporaryDirectory()

    /**
     * Puts the directory of the user for [area] at [path], whatever the operating system says.
     *
     * @param area the area to place.
     * @param path the directory of the area, in the style of the system.
     * @since 1.0.0
     */
    public fun override(area: StorageArea, path: HostPath) {
        checkOpen()
        if (area in overrides) duplicates += area
        overrides[area] = path
    }

    override fun assemble(): DirectoriesConfiguration = DirectoriesConfiguration(
        application = application,
        qualifier = qualifier,
        portableRoot = portableRoot,
        environment = environment,
        host = host,
        home = home,
        temporaryDirectory = temporaryDirectory,
        overrides = overrides,
        duplicates = duplicates,
    )
}
