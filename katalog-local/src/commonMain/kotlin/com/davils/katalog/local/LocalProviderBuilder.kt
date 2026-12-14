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

package com.davils.katalog.local

import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.directories.HostPath
import com.davils.katalog.files.PathStyle
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Declares a [LocalProvider]: the directory of the local disk it serves and how it treats links, writes, watchers and
 * permissions.
 *
 * A builder is used once, inside [localProvider], [local] or [storage], and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class LocalProviderBuilder internal constructor() : ValidatingBuilder<LocalProviderConfiguration>() {
    internal var style: PathStyle = PathStyle.current

    /**
     * The directory the provider serves, an absolute path of the operating system the program runs on; required.
     * Nothing outside it is ever read or written, except through links under [SymbolicLinkPolicy.Follow].
     *
     * @since 1.0.0
     */
    public var root: HostPath? = null

    /**
     * How links below the root are treated; [SymbolicLinkPolicy.FollowInsideRoot] by default.
     *
     * @since 1.0.0
     */
    public var symbolicLinks: SymbolicLinkPolicy = SymbolicLinkPolicy.FollowInsideRoot

    /**
     * Whether a completed write also flushes its directory; [Durability.Durable] by default.
     *
     * @since 1.0.0
     */
    public var durability: Durability = Durability.Durable

    /**
     * Which watcher reports the changes below the root; [WatcherPreference.Native] by default. No watcher lets the
     * provider run on a disk that does not confine access: on Windows it needs the native library of `katalog-files`
     * on the JVM whatever this says.
     *
     * @since 1.0.0
     */
    public var watcher: WatcherPreference = WatcherPreference.Native

    /**
     * Whether every file and directory the provider creates, the root included, is accessible to its owner only:
     * `0600` and `0700` on POSIX and an access list of the owner and the system on Windows, both applied at creation.
     * `false` by default, which gives new files `0644` and new directories `0755`.
     *
     * @since 1.0.0
     */
    public var isOwnerOnly: Boolean = false

    /**
     * Whether a missing root and the directories above it are created when the provider first opens the root;
     * `false` by default.
     *
     * @since 1.0.0
     */
    public var isRootCreated: Boolean = false

    /**
     * How long a staging file left behind by a crash is kept before the provider removes it; one hour by default,
     * at most [LocalLimits.MAX_STAGING_GRACE_HOURS] hours. A shorter period may remove the staging file of a write
     * of another process that is still running.
     *
     * @since 1.0.0
     */
    public var stagingGrace: Duration = 1.hours

    /**
     * The clock that ages staging files; [Clock.System] by default.
     *
     * @since 1.0.0
     */
    public var clock: Clock = Clock.System

    /**
     * The context the blocking calls of the disk run in, such as `Dispatchers.IO`; empty by default, so they run in
     * the context of the caller. The provider never chooses a dispatcher of its own; a watch waits for the watcher of
     * the host in this context for at most 100 milliseconds at a time, so a dispatcher for blocking work keeps it off
     * the thread of its collector.
     *
     * @since 1.0.0
     */
    public var context: CoroutineContext = EmptyCoroutineContext

    /**
     * Where and how much the provider logs, such as the logging of the file system it is mounted in;
     * [FileSystemLogging.None] by default, which writes nothing. The provider writes to the child `local` of its
     * logger; the silenced schemes and the principals of the settings do not apply to it.
     *
     * @since 2.0.0
     */
    public var logging: FileSystemLogging = FileSystemLogging.None

    override fun assemble(): LocalProviderConfiguration = LocalProviderConfiguration(this)
}
