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

package com.davils.katalog.core.file

import com.davils.katalog.core.path.Path

/**
 * A lock a file system took on an entry, held until [release].
 *
 * @since 1.0.0
 */
public interface FileLock {
    /**
     * The path the lock was taken on.
     *
     * @since 1.0.0
     */
    public val path: Path

    /**
     * Whether other shared locks may be held beside this one.
     *
     * @since 1.0.0
     */
    public val isShared: Boolean

    /**
     * Whether the lock is still held.
     *
     * @since 1.0.0
     */
    public val isHeld: Boolean

    /**
     * Releases the lock; releasing it again does nothing.
     *
     * @since 1.0.0
     */
    public suspend fun release()
}
