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

package com.davils.katalog.core.provider

/**
 * What a [FileProvider] can do beyond reading, declared by the capability interfaces it implements.
 *
 * @since 1.0.0
 */
public enum class ProviderCapability {
    /**
     * Writing, creating directories and deleting: [WritableProvider].
     *
     * @since 1.0.0
     */
    Write,

    /**
     * Moving in one step: [MovableProvider].
     *
     * @since 1.0.0
     */
    Move,

    /**
     * Telling about changes: [WatchableProvider].
     *
     * @since 1.0.0
     */
    Watch,

    /**
     * Locking: [LockableProvider].
     *
     * @since 1.0.0
     */
    Lock,

    /**
     * Permissions and owners: [PermissionProvider].
     *
     * @since 1.0.0
     */
    Permissions,

    /**
     * Symbolic links: [LinkProvider].
     *
     * @since 1.0.0
     */
    Links,

    /**
     * Appending only the new bytes: [AppendableProvider].
     *
     * @since 1.1.0
     */
    Append,
    ;

    private fun isDeclaredBy(provider: FileProvider): Boolean = when (this) {
        Write -> provider is WritableProvider
        Move -> provider is MovableProvider
        Watch -> provider is WatchableProvider
        Lock -> provider is LockableProvider
        Permissions -> provider is PermissionProvider
        Links -> provider is LinkProvider
        Append -> provider is AppendableProvider
    }

    /**
     * Reads the capabilities of providers.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * Returns the capabilities [provider] declares.
         *
         * @param provider the provider.
         * @return the capabilities, in the order of this enum.
         * @since 1.0.0
         */
        public fun of(provider: FileProvider): Set<ProviderCapability> =
            entries.filterTo(LinkedHashSet()) { capability -> capability.isDeclaredBy(provider) }
    }
}
