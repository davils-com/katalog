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

import com.davils.katalog.core.access.FileAccess
import com.davils.katalog.core.access.FileAccessBuilder
import com.davils.katalog.core.ignore.IgnoreRules
import com.davils.katalog.core.ignore.IgnoreRulesBuilder
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.limit.FileLimitsBuilder
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.FileProvider
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Declares a mount of a file system: where its entries come from and the rules, limits and resilience it runs with.
 *
 * A mount has exactly one source, a [provider] or an [archive]. A builder is used once and is not safe to share
 * between threads.
 *
 * @property scheme the scheme the mount is attached under.
 * @since 1.0.0
 */
@DavilsDsl
public class MountBuilder internal constructor(public val scheme: Scheme) : ValidatingBuilder<MountConfiguration>() {
    internal var archivePath: Path? = null
        private set

    /**
     * The provider of the entries, which the file system closes when the mount is detached; `null` by default.
     *
     * @since 1.0.0
     */
    public var provider: FileProvider? = null

    /**
     * Whether every operation that changes the mount is refused; `false` by default, always `true` for an archive.
     *
     * A declared read-only mount refuses a change with
     * [com.davils.katalog.core.access.AccessRefusal.ReadOnlyMount]. A mount whose provider cannot write is not
     * read-only by this flag: its changes fail with [com.davils.katalog.core.file.FileFailure.Unsupported] instead,
     * and [Mount.capabilities] tells what its provider can do.
     *
     * @since 1.0.0
     */
    public var isReadOnly: Boolean = false

    /**
     * Whether the file system watches a provider that can watch; `true` by default, always `false` for an archive.
     *
     * @since 1.0.0
     */
    public var isWatched: Boolean = true

    /**
     * How the mount compares names; [CaseSensitivity.Sensitive] by default.
     *
     * @since 1.0.0
     */
    public var caseSensitivity: CaseSensitivity = CaseSensitivity.Sensitive

    /**
     * The most calls the provider runs at the same time, at most [FileSystemLimits.HARD_CONCURRENCY]; a call beyond
     * waits at most [timeout] for a place and fails with `FileFailure.Overloaded` after it; 16 by default.
     *
     * @since 1.0.0
     */
    public var concurrency: Int = DEFAULT_CONCURRENCY

    /**
     * The longest a call to the provider may take, at most [FileSystemLimits.HARD_TIMEOUT]; a call that takes longer
     * is cancelled and fails with `FileFailure.TimedOut`; 30 seconds by default. A read waits at most this long for
     * each chunk.
     *
     * @since 1.0.0
     */
    public var timeout: Duration = DEFAULT_TIMEOUT

    /**
     * The access rules; [FileAccess.ALLOW_ALL] by default.
     *
     * @since 1.0.0
     */
    public var access: FileAccess = FileAccess.ALLOW_ALL

    /**
     * The limits, or `null` for the limits of the file system; `null` by default.
     *
     * They replace the limits of the file system completely, [FileLimits.archive] included, and are not merged with
     * them: a value left out takes the default of [FileLimitsBuilder], not the value of the file system.
     *
     * @since 1.0.0
     */
    public var limits: FileLimits? = null

    /**
     * The ignore rules of this mount, added to those of the file system; [IgnoreRules.NONE] by default.
     *
     * @since 1.0.0
     */
    public var ignore: IgnoreRules = IgnoreRules.NONE

    /**
     * Mounts the archive file at [source], which lies in another mount and is opened by an archive opener of the
     * file system; the mount is read-only and not watched. Entries the archive leaves out because their names are
     * unsafe are counted in [Mount.skippedEntries] and reported once per opening, as described for
     * [com.davils.katalog.core.provider.ArchiveProvider].
     *
     * @param source the archive file.
     * @since 1.0.0
     */
    public fun archive(source: Path) {
        checkOpen()
        archivePath = source
    }

    /**
     * Declares the access rules.
     *
     * @param block declares the rules.
     * @since 1.0.0
     */
    public fun access(block: FileAccessBuilder.() -> Unit) {
        access = nested(FileAccessBuilder(), ::access, block) ?: return
    }

    /**
     * Declares the limits of the mount, starting from the defaults of [FileLimitsBuilder], not from the limits of the
     * file system. They replace the limits of the file system completely, [FileLimits.archive] included: a mount that
     * sets only `maxFileSize` runs with the default value of every other limit.
     *
     * @param block declares the limits.
     * @since 1.0.0
     */
    public fun limits(block: FileLimitsBuilder.() -> Unit) {
        limits = nested(FileLimitsBuilder(), ::limits, block) ?: return
    }

    /**
     * Declares the ignore rules of the mount.
     *
     * @param block declares the rules.
     * @since 1.0.0
     */
    public fun ignore(block: IgnoreRulesBuilder.() -> Unit) {
        ignore = nested(IgnoreRulesBuilder(), ::ignore, block) ?: return
    }

    override fun assemble(): MountConfiguration = MountConfiguration(this)

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default of [concurrency].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_CONCURRENCY: Int = 16

        /**
         * The default of [timeout].
         *
         * @since 1.0.0
         */
        public val DEFAULT_TIMEOUT: Duration = 30.seconds
    }
}
