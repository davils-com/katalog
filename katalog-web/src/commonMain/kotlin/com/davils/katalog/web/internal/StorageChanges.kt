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

package com.davils.katalog.web.internal

import com.davils.katalog.web.WebLimits
import com.davils.katalog.web.WebStorageEvent
import kotlinx.coroutines.flow.Flow

internal fun storageChanges(backend: StorageBackend, prefix: String): Flow<WebStorageEvent> =
    boundedFlow<WebStorageEvent>(
        capacity = WebLimits.MAX_PENDING_CHANGES,
        overflow = WebStorageEvent.Resynchronize,
    ) { offer ->
        backend.subscribe(StorageKeys.MAX_FULL_KEY_LENGTH) { notice -> eventOf(notice, prefix)?.let(offer) }
    }

internal fun eventOf(notice: StorageNotice, prefix: String): WebStorageEvent? {
    val fullKey = notice.key ?: return WebStorageEvent.Resynchronize
    return StorageKeys.ownKeyOf(fullKey, prefix)?.let { key -> eventOf(key = key, isRemoval = notice.isRemoval) }
}

private fun eventOf(key: String, isRemoval: Boolean): WebStorageEvent = when (isRemoval) {
    true -> WebStorageEvent.Removed(key)
    false -> WebStorageEvent.Written(key)
}
