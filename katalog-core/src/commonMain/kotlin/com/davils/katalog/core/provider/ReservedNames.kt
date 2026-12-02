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

/**
 * The names reserved for a file system of Katalog and its providers: every name that starts with `.katalog-`.
 *
 * A file system refuses every operation on a reserved name with an access refusal, so no caller can reach or forge
 * the files a provider stages a write in, and the snapshot never shows them. A provider that stages a write uses
 * [staging] and hides what [isStaging] matches from its listings.
 *
 * @since 1.0.0
 */
public object ReservedNames {
    /**
     * The prefix of every reserved name.
     *
     * @since 1.0.0
     */
    public const val PREFIX: String = ".katalog-"

    private const val STAGING_PREFIX: String = PREFIX + "staging."
    private const val STAGING_SUFFIX: String = ".part"

    /**
     * Tells whether [name] is reserved.
     *
     * @param name the name.
     * @return `true` if it starts with [PREFIX].
     * @since 1.0.0
     */
    public fun isReserved(name: String): Boolean = name.startsWith(PREFIX)

    /**
     * Tells whether [name] is the name of a staged write.
     *
     * @param name the name.
     * @return `true` if it is a name [staging] gives.
     * @since 1.0.0
     */
    public fun isStaging(name: String): Boolean = name.startsWith(STAGING_PREFIX) && name.endsWith(STAGING_SUFFIX)

    /**
     * Returns the name of a staged write for the random [token].
     *
     * @param token a random token of letters and digits that makes the name unique.
     * @return the name, `.katalog-staging.<token>.part`.
     * @since 1.0.0
     */
    public fun staging(token: String): String = STAGING_PREFIX + token + STAGING_SUFFIX
}
