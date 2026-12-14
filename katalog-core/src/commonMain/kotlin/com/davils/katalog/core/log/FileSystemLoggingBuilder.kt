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

package com.davils.katalog.core.log

import com.davils.katalog.core.path.Scheme
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.kheck.Logger

/**
 * Builds the [FileSystemLogging] of a file system or a provider, in [fileSystemLogging] or the `logging { }` block of
 * a [com.davils.katalog.core.FileSystemBuilder].
 *
 * Everything is safe by default: the logger is [Logger.None], failures are shown by their type only and principals
 * are not shown. A builder is used once and is not safe to share between threads.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class FileSystemLoggingBuilder internal constructor() : ValidatingBuilder<FileSystemLogging>() {
    private val silencedSchemes: MutableSet<Scheme> = linkedSetOf()

    override val subject: String get() = "logging"

    /**
     * The logger the file system or the provider writes to, usually one the application takes from its kheck engine:
     * [Logger.None] by default.
     *
     * A file system makes its child loggers once, when it is created, and calls them on the threads of its callers
     * and of its watchers, never under a lock of its own. A logger that throws, even a cancellation, is contained and
     * counted in the `loggingFailures` of the file system or the provider; a `VirtualMachineError` or an
     * `InterruptedException` of the logger is not contained, as everywhere `isolated` of Kore is used. A record
     * written while the same thread is already inside a logger of Katalog is skipped, so a logger that writes to a
     * file system of Katalog cannot recurse; a logger that hands its records to another thread is outside that guard
     * and must not log about the file system it writes to, which [silence] prevents.
     *
     * @throws IllegalStateException if this builder was evaluated already.
     * @since 2.0.0
     */
    public var logger: Logger = Logger.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * How much of failures the log shows: [FailureLogging.Type] by default.
     *
     * @throws IllegalStateException if this builder was evaluated already.
     * @since 2.0.0
     */
    public var failures: FailureLogging = FailureLogging.Type
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Whether a denied operation shows the id of the principal it was denied to: false by default. An id names a user
     * or a service of the application, so this is an opt-in.
     *
     * @throws IllegalStateException if this builder was evaluated already.
     * @since 2.0.0
     */
    public var arePrincipalsLogged: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Never logs what happens on the mount [scheme], such as the mount a logger writes its own records to. The
     * records of the file system as a whole and of a provider are not silenced.
     *
     * @param scheme the scheme.
     * @throws IllegalStateException if this builder was evaluated already.
     * @since 2.0.0
     */
    public fun silence(scheme: Scheme) {
        checkOpen()
        silencedSchemes += scheme
    }

    /**
     * Logs what happens on the mount [scheme] again.
     *
     * @param scheme the scheme.
     * @throws IllegalStateException if this builder was evaluated already.
     * @since 2.0.0
     */
    public fun unsilence(scheme: Scheme) {
        checkOpen()
        silencedSchemes -= scheme
    }

    override fun assemble(): FileSystemLogging = FileSystemLogging(
        logger = logger,
        failures = failures,
        arePrincipalsLogged = arePrincipalsLogged,
        silenced = silencedSchemes.toSet(),
    )
}
