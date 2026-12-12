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

import com.davils.kore.core.annotation.DavilsDsl

/**
 * Declares how [DiskDirectory.create] and [DiskDirectory.ensureExists] create directories: `create { ownerOnly() }`.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class CreateOptions internal constructor() {
    internal var isOwnerOnly: Boolean = false

    internal val permissions: Set<PosixPermission>? get() = PosixPermission.OWNER_ONLY_DIRECTORY.takeIf { isOwnerOnly }

    /**
     * Makes every directory the call creates accessible only to its owner on POSIX, `rwx------`. Windows ignores it.
     *
     * @since 2.0.0
     */
    public fun ownerOnly() {
        isOwnerOnly = true
    }
}
