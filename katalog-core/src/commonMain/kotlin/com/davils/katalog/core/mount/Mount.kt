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

package com.davils.katalog.core.mount

import com.davils.katalog.core.access.FileAccess
import com.davils.katalog.core.internal.runtime.AttachedMount
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.ArchiveProvider
import com.davils.katalog.core.provider.ProviderCapability
import kotlinx.coroutines.flow.StateFlow

/**
 * A mount attached to a file system: a scheme, the provider behind it and the rules it runs with.
 *
 * @since 1.0.0
 */
public class Mount internal constructor(private val attached: AttachedMount) {
    /**
     * The declaration the mount was attached with.
     *
     * @since 1.0.0
     */
    public val configuration: MountConfiguration get() = attached.configuration

    /**
     * The scheme of the mount.
     *
     * @since 1.0.0
     */
    public val scheme: Scheme get() = attached.scheme

    /**
     * Whether the mount was declared read-only, with [MountBuilder.isReadOnly] or as an archive, so that it refuses
     * every change with [com.davils.katalog.core.access.AccessRefusal.ReadOnlyMount]. A mount whose provider cannot
     * write reports `false` and its changes fail with [com.davils.katalog.core.file.FileFailure.Unsupported];
     * [capabilities] tells whether its provider can write at all.
     *
     * @since 1.0.0
     */
    public val isReadOnly: Boolean get() = attached.configuration.isReadOnly

    /**
     * How the mount compares names.
     *
     * @since 1.0.0
     */
    public val caseSensitivity: CaseSensitivity get() = attached.sensitivity

    /**
     * The access rules of the mount.
     *
     * @since 1.0.0
     */
    public val access: FileAccess get() = attached.configuration.access

    /**
     * The limits the mount runs with: its own or those of the file system.
     *
     * @since 1.0.0
     */
    public val limits: FileLimits get() = attached.limits

    /**
     * What the provider of the mount can do beyond reading.
     *
     * @since 1.0.0
     */
    public val capabilities: Set<ProviderCapability> get() = ProviderCapability.of(attached.provider)

    /**
     * The number of entries the archive of the mount left out because their names are unsafe, as its
     * [ArchiveProvider] tells it; `0` for a mount that reads no archive or whose provider does not tell it. The
     * entries themselves are never shown.
     *
     * @since 2.0.0
     */
    public val skippedEntries: Int get() = (attached.archive?.provider as? ArchiveProvider)?.skippedEntries ?: 0

    /**
     * The state of the watcher of the mount, or `null` if the mount is not watched.
     *
     * @since 1.0.0
     */
    public val watcherState: StateFlow<WatcherState>? get() = attached.watcher?.state

    override fun equals(other: Any?): Boolean = other is Mount && attached === other.attached

    override fun hashCode(): Int = attached.hashCode()

    /**
     * Returns the mount with its scheme and source.
     *
     * @return the mount.
     * @since 1.0.0
     */
    override fun toString(): String = "Mount($scheme, readOnly=$isReadOnly)"
}
