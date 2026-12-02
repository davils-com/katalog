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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.path.RelativePath

/**
 * A provider that reports and changes permissions and owners.
 *
 * @since 1.0.0
 */
public interface PermissionProvider : FileProvider {
    /**
     * Returns the permissions of the entry at [path].
     *
     * @param path the entry.
     * @return the permissions, or [FileFailure.NotFound].
     * @since 1.0.0
     */
    public suspend fun permissions(path: RelativePath): ProviderResult<FilePermissions>

    /**
     * Gives the entry at [path] the permissions [permissions].
     *
     * @param path the entry.
     * @param permissions the new permissions.
     * @return success, or [FileFailure.NotFound].
     * @since 1.0.0
     */
    public suspend fun setPermissions(path: RelativePath, permissions: FilePermissions): ProviderResult<Unit>

    /**
     * Returns the owner of the entry at [path].
     *
     * @param path the entry.
     * @return the owner, or [FileFailure.NotFound].
     * @since 1.0.0
     */
    public suspend fun owner(path: RelativePath): ProviderResult<FileOwner>
}
