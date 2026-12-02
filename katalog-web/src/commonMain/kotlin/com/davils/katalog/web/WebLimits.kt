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
 * The upper bounds that the storage of the browser is held to: the keys and values of a [WebStorage] and the entries,
 * transfers, locks and messages of the origin private file system.
 *
 * Every limit is checked before work that grows with the input; what goes beyond a limit is refused, never truncated.
 * The `HARD_*` ceilings bound what a configuration may raise a default to. Raising a limit is a compatible change,
 * lowering one a breaking change.
 *
 * @since 1.0.0
 */
public object WebLimits {
    /**
     * The longest prefix of a [WebStorage], in characters.
     *
     * @since 1.0.0
     */
    public const val MAX_PREFIX_LENGTH: Int = 64

    /**
     * The longest key of a [WebStorage] without its prefix, in characters.
     *
     * @since 1.0.0
     */
    public const val MAX_KEY_LENGTH: Int = 192

    /**
     * The default of [WebStorageConfiguration.maxValueLength], in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_VALUE_LENGTH: Int = 65_536

    /**
     * The highest [WebStorageConfiguration.maxValueLength] a configuration may declare, in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val HARD_MAX_VALUE_LENGTH: Int = 1_048_576

    /**
     * The default of [WebStorageConfiguration.maxKeys].
     *
     * @since 1.0.0
     */
    public const val MAX_KEYS: Int = 1_024

    /**
     * The highest [WebStorageConfiguration.maxKeys] a configuration may declare.
     *
     * @since 1.0.0
     */
    public const val HARD_MAX_KEYS: Int = 16_384

    /**
     * The most entries of all prefixes that a [WebStorage] scans to find the keys of its own prefix; an area with more
     * entries is refused with [WebStorageFailure.TooManyEntries].
     *
     * @since 1.0.0
     */
    public const val MAX_SCANNED_ENTRIES: Int = 65_536

    /**
     * The most changes of other tabs that wait for the collector of [WebStorage.changes]; beyond it they collapse into
     * one [WebStorageEvent.Resynchronize].
     *
     * @since 1.0.0
     */
    public const val MAX_PENDING_CHANGES: Int = 256

    /**
     * The longest name of a file or a directory of the origin private file system, in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_ENTRY_NAME_LENGTH: Int = 255

    /**
     * The deepest path of the origin private file system, in names below its root.
     *
     * @since 1.0.0
     */
    public const val MAX_DEPTH: Int = 64

    /**
     * The most entries of one directory of the origin private file system that a listing takes.
     *
     * @since 1.0.0
     */
    public const val MAX_DIRECTORY_ENTRIES: Int = 65_536

    /**
     * The most bytes that cross between WebAssembly and JavaScript in one read or write of a file.
     *
     * @since 1.0.0
     */
    public const val MAX_TRANSFER_CHUNK: Int = 65_536

    /**
     * The longest name of a Web Lock or of a broadcast channel, in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_LOCK_NAME_LENGTH: Int = 1_024

    /**
     * The longest message on a broadcast channel between the tabs of the origin, in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_BROADCAST_LENGTH: Int = 4_096
}
