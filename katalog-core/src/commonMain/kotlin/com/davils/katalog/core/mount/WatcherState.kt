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

package com.davils.katalog.core.mount

private const val HASH_FACTOR: Int = 31

/**
 * Where the watcher of a mount stands.
 *
 * @since 1.0.0
 */
public sealed interface WatcherState {
    /**
     * The watcher starts the watch of its provider.
     *
     * @since 1.0.0
     */
    public object Starting : WatcherState {
        /**
         * Returns `Starting`.
         *
         * @return the state.
         * @since 1.0.0
         */
        override fun toString(): String = "Starting"
    }

    /**
     * The watch runs and its hints reach the snapshot.
     *
     * @since 1.0.0
     */
    public object Watching : WatcherState {
        /**
         * Returns `Watching`.
         *
         * @return the state.
         * @since 1.0.0
         */
        override fun toString(): String = "Watching"
    }

    /**
     * The watch failed and starts again after a delay.
     *
     * @property attempt how many times in a row it failed.
     * @property cause the simple type name of what failed, or the kind of the failure.
     * @since 1.0.0
     */
    public class Restarting internal constructor(public val attempt: Int, public val cause: String) : WatcherState {
        override fun equals(other: Any?): Boolean =
            other is Restarting && attempt == other.attempt && cause == other.cause

        override fun hashCode(): Int = attempt * HASH_FACTOR + cause.hashCode()

        /**
         * Returns the state with the attempt and the cause.
         *
         * @return the state.
         * @since 1.0.0
         */
        override fun toString(): String = "Restarting(attempt=$attempt, cause=$cause)"
    }

    /**
     * The watch failed too often in a row and the watcher gave up.
     *
     * @property cause the simple type name of what failed last, or the kind of the failure.
     * @since 1.0.0
     */
    public class Failed internal constructor(public val cause: String) : WatcherState {
        override fun equals(other: Any?): Boolean = other is Failed && cause == other.cause

        override fun hashCode(): Int = cause.hashCode()

        /**
         * Returns the state with the cause.
         *
         * @return the state.
         * @since 1.0.0
         */
        override fun toString(): String = "Failed(cause=$cause)"
    }

    /**
     * The mount was detached or the file system closed, and the watch ended for good.
     *
     * @since 1.0.0
     */
    public object Stopped : WatcherState {
        /**
         * Returns `Stopped`.
         *
         * @return the state.
         * @since 1.0.0
         */
        override fun toString(): String = "Stopped"
    }
}
