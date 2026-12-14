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

import com.davils.katalog.web.internal.PrefixedStorage
import com.davils.katalog.web.internal.StorageBackend
import com.davils.katalog.web.internal.storageChanges
import kotlinx.coroutines.flow.Flow

/**
 * A key-value area of the Web Storage of the origin, such as the settings of an application in `localStorage`, that
 * sees only the entries whose key starts with its [prefix][WebStorageConfiguration.prefix].
 *
 * ```kotlin
 * val storage = webStorage(WebStorageArea.Local) { prefix = "inventory." }
 * storage.set("window.width", "1440")
 * val width: String? = storage.get("window.width").valueOrNull()
 * ```
 *
 * A key is 1 to [WebLimits.MAX_KEY_LENGTH] ASCII letters, digits and the characters `.`, `-`, `_`, `$` and `:`; it is
 * stored as the prefix followed by the key. Entries of other prefixes are never listed, counted, changed or cleared,
 * and an entry of the prefix whose rest breaks the grammar of keys is invisible. Every operation returns a
 * [WebStorageResult] instead of throwing: [WebStorageFailure.Unavailable] where the runtime has no Web Storage, which
 * on the JVM, on Kotlin/Native, under Node.js, Deno and Bun and in web workers is always the case, and the other
 * failures for what the browser or the limits refuse. Web Storage keeps text in plain form for every script of the
 * origin, so it holds no secrets. The storage is meant for the thread of the page; on the JVM and on Kotlin/Native it
 * is safe to share, as nothing is ever stored.
 *
 * @since 1.0.0
 */
public class WebStorage internal constructor(
    /**
     * The validated declaration of the storage.
     *
     * @since 1.0.0
     */
    public val configuration: WebStorageConfiguration,
    backend: StorageBackend,
) {
    private val storage: PrefixedStorage = PrefixedStorage(configuration = configuration, backend = backend)

    /**
     * The changes that other tabs and windows of the origin make to the keys of the prefix, from the `storage` event
     * of the browser, filtered to the [area][WebStorageConfiguration.area] and the prefix.
     *
     * The flow is cold: each collector listens from the moment it starts until it is cancelled. A
     * [WebStorageEvent.Resynchronize] means that the area was cleared or that more than
     * [WebLimits.MAX_PENDING_CHANGES] changes waited for the collector; it reads the keys again. Where the runtime
     * has no Web Storage the flow completes without an event.
     *
     * @since 1.0.0
     */
    public val changes: Flow<WebStorageEvent> = storageChanges(backend = backend, prefix = configuration.prefix)

    /**
     * Whether the runtime offers the Web Storage area at this moment; a browser may still refuse single operations.
     *
     * @since 1.0.0
     */
    public val isAvailable: Boolean get() = storage.isAvailable()

    /**
     * Reads the value under [key].
     *
     * @param key the key without the prefix.
     * @return the value, `null` if the key is absent, or [WebStorageFailure.InvalidKey],
     * [WebStorageFailure.ValueTooLong] for a stored value longer than [WebStorageConfiguration.maxValueLength], or the
     * failure of the browser.
     * @since 1.0.0
     */
    public fun get(key: String): WebStorageResult<String?> = storage.get(key)

    /**
     * Writes [value] under [key], replacing what was stored there.
     *
     * @param key the key without the prefix.
     * @param value the value of at most [WebStorageConfiguration.maxValueLength] UTF-16 code units.
     * @return [Unit] on success, or [WebStorageFailure.InvalidKey], [WebStorageFailure.ValueTooLong],
     * [WebStorageFailure.TooManyKeys] for a new key beyond [WebStorageConfiguration.maxKeys],
     * [WebStorageFailure.QuotaExceeded] or another failure of the browser.
     * @since 1.0.0
     */
    public fun set(key: String, value: String): WebStorageResult<Unit> = storage.set(key = key, value = value)

    /**
     * Removes the value under [key].
     *
     * @param key the key without the prefix.
     * @return whether a value was stored under the key, or [WebStorageFailure.InvalidKey] or the failure of the
     * browser.
     * @since 1.0.0
     */
    public fun remove(key: String): WebStorageResult<Boolean> = storage.remove(key)

    /**
     * Lists the keys of the prefix, without the prefix and sorted.
     *
     * @return the keys, or [WebStorageFailure.TooManyEntries] for an area of more than
     * [WebLimits.MAX_SCANNED_ENTRIES] entries, or the failure of the browser.
     * @since 1.0.0
     */
    public fun keys(): WebStorageResult<List<String>> = storage.keys()

    /**
     * Counts the keys of the prefix.
     *
     * @return the number of keys, or the failure of [keys].
     * @since 1.0.0
     */
    public fun count(): WebStorageResult<Int> = storage.count()

    /**
     * Removes every key of the prefix and nothing else of the area.
     *
     * @return the number of removed keys, or the failure of [keys] or of the first removal the browser refused; the
     * keys before that one are removed.
     * @since 1.0.0
     */
    public fun clear(): WebStorageResult<Int> = storage.clear()

    override fun toString(): String = "WebStorage(area=${configuration.area}, prefix=${configuration.prefix})"
}
