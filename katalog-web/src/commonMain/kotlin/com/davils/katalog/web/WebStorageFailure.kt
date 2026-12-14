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

/**
 * Why an operation of a [WebStorage] did not succeed.
 *
 * @since 1.0.0
 */
public enum class WebStorageFailure {
    /**
     * The runtime offers no Web Storage: the JVM, Kotlin/Native, Node.js, Deno, Bun, a web worker, an opaque origin
     * such as a sandboxed frame, or a browser that disabled storage for the origin.
     *
     * @since 1.0.0
     */
    Unavailable,

    /**
     * The browser refused the write because the quota of the origin is used up.
     *
     * @since 1.0.0
     */
    QuotaExceeded,

    /**
     * The browser refused the operation for another reason, such as a security policy of the origin.
     *
     * @since 1.0.0
     */
    Refused,

    /**
     * The key is empty, longer than [WebLimits.MAX_KEY_LENGTH] or contains a character outside the grammar of keys.
     *
     * @since 1.0.0
     */
    InvalidKey,

    /**
     * The value to write, or the value stored under the key, is longer than [WebStorageConfiguration.maxValueLength].
     *
     * @since 1.0.0
     */
    ValueTooLong,

    /**
     * A new key would exceed [WebStorageConfiguration.maxKeys] keys under the prefix.
     *
     * @since 1.0.0
     */
    TooManyKeys,

    /**
     * The area holds more than [WebLimits.MAX_SCANNED_ENTRIES] entries of all prefixes, so the keys of the prefix
     * cannot be listed within the limits.
     *
     * @since 1.0.0
     */
    TooManyEntries,
}
