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
import kotlinx.coroutines.flow.Flow

/**
 * A provider that tells the file system when something below its root changes.
 *
 * The file system starts a watch when a watched mount is attached and keeps it running: [watch] runs through the
 * timeout and the bulkhead of the mount, and the flow it returns is collected for as long as the mount lives. When
 * [watch] fails, or the flow fails or ends, the file system waits with the one backoff of its watchers, which grows
 * the delay and spreads it with jitter, and starts again; after every start it lists the whole mount again. After
 * too many failures in a row it gives up and reports the watcher as failed. A provider therefore never restarts or
 * retries a watch itself.
 *
 * @since 1.0.0
 */
public interface WatchableProvider : FileProvider {
    /**
     * Starts watching the whole provider and returns the flow of its hints.
     *
     * The flow emits [ProviderHint.Touched], [ProviderHint.Moved] and, where the provider lost track, such as after
     * an overflow of the queue of the operating system, [ProviderHint.Resync]. It runs until it is cancelled, which
     * must release everything the watch holds, or until the watch breaks, which it reports by failing or ending. A
     * resync is answered with a refresh that emits only the differences it finds, not with a
     * [com.davils.katalog.core.event.FileEvent.Resynchronized]; see [ProviderHint.Resync].
     *
     * @return the flow of hints, or a failure such as [FileFailure.Unavailable] if no watch can start.
     * @since 1.0.0
     */
    public suspend fun watch(): ProviderResult<Flow<ProviderHint>>
}
