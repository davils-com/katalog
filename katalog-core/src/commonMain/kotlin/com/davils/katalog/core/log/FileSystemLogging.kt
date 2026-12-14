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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.core.log

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.path.Scheme
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.kheck.Logger

/**
 * The validated logging settings of a file system or a provider of the local disk, built by [fileSystemLogging].
 *
 * A file system writes what happens in it to the children of [logger]: `mounts`, `watchers`, `access`, `appends`,
 * `health` and `resilience`, the last one for the bulkheads and timeouts of kontinuity behind every call of a
 * provider. A provider of the local disk writes to the child `local`. The children are made once, when the file
 * system or the provider is created, and never under a lock.
 *
 * Only what changes the state of a file system is logged: mounts that are attached, refused or detached, the lifecycle
 * of watchers, rotations of appenders, the edges of its health, the results of closing and releasing that a file system
 * otherwise drops, and the fallback of a watcher of the local disk. The health is logged as degraded once at least half
 * of the recent operations failed through a timeout, an overload or a fault of a provider, and as recovered only once
 * fewer than a quarter did, so a share at the edge never logs per operation. A denied access, a broken limit, a refused
 * name and the entries an opened archive left out are logged at the debug level, and a breach of the confinement of a
 * mount at its occurrences that are a power of two. Nothing is logged on the path of an operation that succeeds, and no
 * path, no name of a file, no content and no pattern of an access rule is ever logged: a record names its mount by its
 * scheme. The ids of principals and the messages of failures reach the log only when the matching setting asks for
 * them, and every text of a record that comes from elsewhere, such as the type of a failure, is cut to
 * [MAXIMUM_TEXT_LENGTH] characters. The failure of foreign code that may repeat, such as an event bus that throws or a
 * lock of a provider that fails to release, is logged once per file system or mount.
 *
 * A disabled level costs one check of the level and allocates nothing. Settings are immutable and safe to share
 * between threads.
 *
 * @property logger the logger; [Logger.None] writes nothing.
 * @property failures how much of failures the log shows.
 * @property arePrincipalsLogged whether a denied operation shows the id of its principal.
 * @param silenced the schemes of the mounts that are never logged.
 * @since 2.0.0
 */
public class FileSystemLogging internal constructor(
    public val logger: Logger,
    public val failures: FailureLogging,
    public val arePrincipalsLogged: Boolean,
    silenced: Set<Scheme>,
) : Validatable {
    /**
     * The schemes of the mounts that are never logged, at most [MAXIMUM_SILENCED].
     *
     * @since 2.0.0
     */
    public val silenced: Set<Scheme> = silenced.immutableSet()

    private val fields: List<Any>
        get() = listOf(logger, failures, arePrincipalsLogged, silenced)

    private val loggerName: String
        get() = isolated { logger.name.toString() }.getOrDefault(UNNAMED)

    /**
     * Checks the number of silenced schemes.
     *
     * @receiver the validation that collects the violations.
     * @since 2.0.0
     */
    override fun ValidationScope.validate() {
        if (silenced.size <= MAXIMUM_SILENCED) return
        fail(
            ::silenced,
            "silences ${silenced.size} schemes, but at most $MAXIMUM_SILENCED",
            FileSystemViolationCodes.TOO_MANY,
        )
    }

    /**
     * Tells whether [other] holds the same settings.
     *
     * @param other the object to compare with.
     * @return true if [other] holds the same settings.
     * @since 2.0.0
     */
    override fun equals(other: Any?): Boolean = other is FileSystemLogging && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 2.0.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the settings with the name of the logger, or `?` if the logger cannot tell it, and the number of silenced
     * schemes.
     *
     * @return the settings as text.
     * @since 2.0.0
     */
    override fun toString(): String =
        "FileSystemLogging(logger=$loggerName, failures=$failures, arePrincipalsLogged=$arePrincipalsLogged, " +
            "silenced=${silenced.size})"

    /**
     * The defaults and the bounds of the settings.
     *
     * @since 2.0.0
     */
    public companion object {
        private const val UNNAMED: String = "?"

        /**
         * The most schemes one setting silences.
         *
         * @since 2.0.0
         */
        public const val MAXIMUM_SILENCED: Int = 64

        /**
         * The most characters of a text from elsewhere that a record shows, such as the type of a failure or the id
         * of a principal; a longer text is cut to this length.
         *
         * @since 2.0.0
         */
        public const val MAXIMUM_TEXT_LENGTH: Int = 128

        /**
         * The settings of a file system or a provider that sets none: it writes nothing.
         *
         * @since 2.0.0
         */
        public val None: FileSystemLogging = FileSystemLogging(
            logger = Logger.None,
            failures = FailureLogging.Type,
            arePrincipalsLogged = false,
            silenced = emptySet(),
        )
    }
}
