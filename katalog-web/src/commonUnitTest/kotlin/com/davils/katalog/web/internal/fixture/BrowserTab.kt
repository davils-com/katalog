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

package com.davils.katalog.web.internal.fixture

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.web.OpfsProvider
import com.davils.katalog.web.internal.OpfsSeams
import com.davils.katalog.web.opfsProvider

internal class BrowserTab(
    val opfs: MemoryOpfs = MemoryOpfs(),
    val locks: MemoryWebLocks = MemoryWebLocks(),
    val hub: MemoryBroadcastHub = MemoryBroadcastHub(),
    val observers: RecordingObservers = RecordingObservers(),
) {
    fun provider(root: String = "app/files", isObserving: Boolean = true): OpfsProvider = opfsProvider {
        this.root = RelativePath.parse(root)
        this.isObserving = isObserving
        seams = OpfsSeams(backend = opfs, locks = locks, broadcast = hub, observers = observers)
    }

    fun sharing(): BrowserTab = BrowserTab(opfs = opfs, locks = locks, hub = hub, observers = RecordingObservers())
}
