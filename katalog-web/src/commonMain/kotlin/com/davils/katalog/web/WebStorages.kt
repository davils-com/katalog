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

import com.davils.katalog.web.internal.storageBackendOf

/**
 * Opens a key-value area of the Web Storage of the origin that sees only the keys with the declared prefix.
 *
 * ```kotlin
 * val settings = webStorage(WebStorageArea.Local) { prefix = "inventory." }
 * ```
 *
 * Opening never fails because of the runtime: where there is no Web Storage, such as on the JVM or on Kotlin/Native,
 * every operation of the storage returns [WebStorageFailure.Unavailable].
 *
 * @param area the area of the origin, [WebStorageArea.Local] by default.
 * @param block declares the prefix and the limits.
 * @return the storage.
 * @throws com.davils.kore.core.validation.report.ValidationException if a declaration breaks a rule, with the codes
 * of [WebViolationCodes].
 * @since 1.0.0
 */
public fun webStorage(area: WebStorageArea = WebStorageArea.Local, block: WebStorageBuilder.() -> Unit): WebStorage {
    val builder = WebStorageBuilder(area)
    builder.block()
    val backend = builder.backend ?: storageBackendOf(area)
    return WebStorage(configuration = builder.build(), backend = backend)
}
