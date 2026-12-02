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
import com.davils.katalog.core.path.RelativePath
import kotlin.time.Duration

/**
 * A provider that locks entries.
 *
 * @since 1.0.0
 */
public interface LockableProvider : FileProvider {
    /**
     * Takes a lock on the entry at [path], waiting at most [timeout] for a conflicting lock to go away.
     *
     * Any number of shared locks may be held together; an exclusive lock excludes every other lock. A provider never
     * waits longer than [timeout] and never blocks a thread while it waits.
     *
     * @param path the entry.
     * @param isShared whether the lock is shared.
     * @param timeout how long to wait; zero to try once.
     * @return the lock, [FileFailure.NotFound] or [FileFailure.Locked] if the wait ended.
     * @since 1.0.0
     */
    public suspend fun lock(path: RelativePath, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock>
}
