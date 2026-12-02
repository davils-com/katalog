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

package com.davils.katalog.web

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.web.internal.OpfsSeams
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares where in the origin private file system an [OpfsProvider] keeps its files and how it tells other tabs
 * about changes.
 *
 * A builder is used once, inside [opfsProvider], and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class OpfsProviderBuilder internal constructor() : ValidatingBuilder<OpfsProviderConfiguration>() {
    internal var seams: OpfsSeams? = null

    /**
     * The directory below the root of the origin private file system that is the root of the provider, such as
     * `inventory/files`; the whole origin private file system by default. Every name is a valid name of the origin
     * private file system and none is reserved by `ReservedNames`; the directories are created on first use.
     *
     * @since 1.0.0
     */
    public var root: RelativePath = RelativePath.EMPTY

    /**
     * The prefix of the names of the Web Locks and of the broadcast channel of the provider, such as `inventory:`;
     * `katalog.opfs:` by default. It follows the grammar of the prefix of a [WebStorage]; providers with the same
     * namespace and [root] share their locks and their change hints across the tabs of the origin.
     *
     * @since 1.0.0
     */
    public var namespace: String = DEFAULT_NAMESPACE

    /**
     * Whether the provider tells the other tabs of the origin about its writes, moves and deletions through a
     * `BroadcastChannel`, and listens to theirs while it is watched; `true` by default.
     *
     * @since 1.0.0
     */
    public var isBroadcasting: Boolean = true

    /**
     * Whether a watch also uses the `FileSystemObserver` of the browser where it exists, which reports changes of
     * every context of the origin, workers included; `true` by default.
     *
     * @since 1.0.0
     */
    public var isObserving: Boolean = true

    override fun assemble(): OpfsProviderConfiguration = OpfsProviderConfiguration(
        root = root,
        namespace = namespace,
        isBroadcasting = isBroadcasting,
        isObserving = isObserving,
    )

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default [namespace].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_NAMESPACE: String = "katalog.opfs:"
    }
}
