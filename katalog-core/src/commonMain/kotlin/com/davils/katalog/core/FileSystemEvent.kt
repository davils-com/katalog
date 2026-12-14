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

package com.davils.katalog.core

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.Scheme
import com.davils.konfetti.core.Event
import com.davils.konfetti.core.TopicKey

/**
 * What happened to a file system as a whole, published on the konfetti topic [TOPIC] of the event bus the file
 * system was built with.
 *
 * Events show schemes, operations, numbers and simple type names only, never a path, a name of an entry or a
 * message of a provider; the change events of the entries are [com.davils.katalog.core.event.FileEvent]s.
 *
 * @property scheme the scheme of the mount the event concerns.
 * @since 1.0.0
 */
public sealed class FileSystemEvent(public val scheme: Scheme) : Event {
    /**
     * A mount was attached.
     *
     * @property isArchive whether the mount reads an archive.
     * @since 1.0.0
     */
    public class MountAttached internal constructor(scheme: Scheme, public val isArchive: Boolean) : FileSystemEvent(
        scheme,
    ) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "MountAttached($scheme, isArchive=$isArchive)"
    }

    /**
     * A mount was detached and its provider closed.
     *
     * @since 1.0.0
     */
    public class MountDetached internal constructor(scheme: Scheme) : FileSystemEvent(scheme) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "MountDetached($scheme)"
    }

    /**
     * The watcher of a mount failed and restarts after a delay.
     *
     * @property attempt how many times in a row it failed.
     * @property cause the simple type name of what failed, or the kind of the failure the provider reported.
     * @since 1.0.0
     */
    public class WatcherFailed internal constructor(
        scheme: Scheme,
        public val attempt: Int,
        public val cause: String,
    ) : FileSystemEvent(scheme) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "WatcherFailed($scheme, attempt=$attempt, cause=$cause)"
    }

    /**
     * The watcher of a mount runs again after it failed.
     *
     * @since 1.0.0
     */
    public class WatcherRecovered internal constructor(scheme: Scheme) : FileSystemEvent(scheme) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "WatcherRecovered($scheme)"
    }

    /**
     * The watcher of a mount failed too often in a row and gave up; the mount stays usable without watching.
     *
     * @property cause the simple type name of what failed last, or the kind of the failure.
     * @since 1.0.0
     */
    public class WatcherGivenUp internal constructor(scheme: Scheme, public val cause: String) : FileSystemEvent(
        scheme,
    ) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "WatcherGivenUp($scheme, cause=$cause)"
    }

    /**
     * An operation was refused by the access of its mount.
     *
     * @property operation the operation.
     * @property refusal why it was refused.
     * @property principal the id of the principal of the caller, or `null` for a caller without one.
     * @since 1.0.0
     */
    public class AccessDenied internal constructor(
        scheme: Scheme,
        public val operation: FileOperation,
        public val refusal: AccessRefusal,
        public val principal: String?,
    ) : FileSystemEvent(scheme) {
        /**
         * Returns the event without the principal.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "AccessDenied($scheme, $operation, ${refusal.toString().substringBefore(
            '(',
        )})"
    }

    /**
     * An operation ran into a limit.
     *
     * @property limit which limit.
     * @property actual the value that broke it, as far as it was counted.
     * @property allowed the value the limit allows.
     * @since 1.0.0
     */
    public class LimitExceeded internal constructor(
        scheme: Scheme,
        public val limit: FileLimit,
        public val actual: Long,
        public val allowed: Long,
    ) : FileSystemEvent(scheme) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "LimitExceeded($scheme, $limit, actual=$actual, allowed=$allowed)"
    }

    /**
     * The provider of a mount refused a path that would have left its root.
     *
     * @property operation the operation that was refused.
     * @since 1.0.0
     */
    public class ConfinementBreached internal constructor(scheme: Scheme, public val operation: FileOperation) :
        FileSystemEvent(scheme) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "ConfinementBreached($scheme, $operation)"
    }

    /**
     * An appender rotated its file: the file was renamed to its first rotated name and a new file was started.
     *
     * @since 1.1.0
     */
    public class Rotated internal constructor(scheme: Scheme) : FileSystemEvent(scheme) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 1.1.0
         */
        override fun toString(): String = "Rotated($scheme)"
    }

    /**
     * An archive was opened with entries left out because their names are unsafe, for a mount of the archive or for a
     * path that lies in it. The scheme is that of the mount the archive file lies in; the event is published once per
     * opening of the archive and never names an entry.
     *
     * @property count the number of entries left out, at least `1`.
     * @since 2.0.0
     */
    public class EntriesSkipped internal constructor(scheme: Scheme, public val count: Int) : FileSystemEvent(scheme) {
        /**
         * Returns the event.
         *
         * @return the event.
         * @since 2.0.0
         */
        override fun toString(): String = "EntriesSkipped($scheme, count=$count)"
    }

    /**
     * The topic of the events of a file system.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The key of the topic `katalog`, which a file system declares on its event bus if it is not
         * declared yet.
         *
         * @since 1.0.0
         */
        public val TOPIC: TopicKey<FileSystemEvent> = TopicKey("katalog")
    }
}
