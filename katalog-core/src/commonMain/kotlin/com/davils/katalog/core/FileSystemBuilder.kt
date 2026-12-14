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

import com.davils.katalog.core.ignore.IgnoreRules
import com.davils.katalog.core.ignore.IgnoreRulesBuilder
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.limit.FileLimitsBuilder
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.log.FileSystemLoggingBuilder
import com.davils.katalog.core.mount.MountBuilder
import com.davils.katalog.core.mount.MountConfiguration
import com.davils.katalog.core.mount.RestartBackoff
import com.davils.katalog.core.mount.RestartBackoffBuilder
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.ArchiveOpener
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.random.SecureEntropy
import kotlinx.coroutines.CoroutineScope
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Declares a [FileSystem]: its mounts, the archive openers, the rules, the limits, the telemetry and the settings of
 * its snapshot, its events and its watchers.
 *
 * A builder is used once, inside [fileSystem], and is not safe to share between threads.
 *
 * @property scope the scope whose children run the work of the file system: the refreshes and the watchers. The
 * file system never chooses a dispatcher of its own and ends its work when the scope ends or when it is closed.
 * @since 1.0.0
 */
@DavilsDsl
public class FileSystemBuilder internal constructor(public val scope: CoroutineScope) :
    ValidatingBuilder<FileSystemConfiguration>() {
    private val mounts: MutableMap<String, MountConfiguration> = linkedMapOf()
    private val openers: MutableList<ArchiveOpener> = mutableListOf()

    /**
     * The source of time of the timeouts, the windows of hints and the meters; [TimeSource.Monotonic] by default.
     * A test hands the time source of its virtual scheduler.
     *
     * @since 1.0.0
     */
    public var timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic

    /**
     * The randomness that spreads the delays of the watchers; [SecureEntropy] by default.
     *
     * @since 1.0.0
     */
    public var entropy: Entropy = SecureEntropy

    /**
     * The tracer of the spans `katalog.operation`; [Tracer.None] by default.
     *
     * @since 1.0.0
     */
    public var tracer: Tracer = Tracer.None

    /**
     * The event bus that receives the [FileSystemEvent]s on the topic `katalog`, or `null` for none; `null`
     * by default.
     *
     * @since 1.0.0
     */
    public var events: EventBus? = null

    /**
     * The registry of the meters `katalog.operations`, `katalog.operation.duration`,
     * `katalog.bytes`, `katalog.refusals`, `katalog.watchers`,
     * `katalog.snapshot.nodes` and `katalog.rejected_events`, or `null` for none; `null` by default.
     *
     * @since 1.0.0
     */
    public var meters: MeterRegistry? = null

    /**
     * How many change batches a subscriber may lag behind before it misses batches and receives a resynchronisation,
     * at most [FileSystemLimits.HARD_CHANGE_BUFFER]; 256 by default.
     *
     * @since 1.0.0
     */
    public var changeBuffer: Int = DEFAULT_CHANGE_BUFFER

    /**
     * The most bytes of one chunk of a read, at most [FileSystemLimits.HARD_CHUNK_SIZE]; 64 kibibytes by default.
     *
     * @since 1.0.0
     */
    public var chunkSize: Int = DEFAULT_CHUNK_SIZE

    /**
     * How long a watcher waits for further hints after one before it refreshes; 50 milliseconds by default.
     *
     * @since 1.0.0
     */
    public var hintDebounce: Duration = DEFAULT_HINT_DEBOUNCE

    /**
     * The longest a hint waits before it is folded into a refresh, not shorter than [hintDebounce]; 500 milliseconds
     * by default.
     *
     * @since 1.0.0
     */
    public var hintMaxLatency: Duration = DEFAULT_HINT_MAX_LATENCY

    /**
     * How many hints of a watcher wait at most; beyond, the watcher lists the whole mount again, at most
     * [FileSystemLimits.HARD_HINT_CAPACITY]; 8 192 by default.
     *
     * @since 1.0.0
     */
    public var hintCapacity: Int = DEFAULT_HINT_CAPACITY

    /**
     * The most entries the snapshot holds, at least the most entries of one listing plus one per mount and at most
     * [FileSystemLimits.HARD_SNAPSHOT_NODES]; 500 000 by default.
     *
     * @since 1.0.0
     */
    public var maxSnapshotNodes: Int = DEFAULT_MAX_SNAPSHOT_NODES

    /**
     * How many directories a refresh lists at the same time, at most [FileSystemLimits.HARD_CONCURRENCY]; 8 by
     * default.
     *
     * @since 1.0.0
     */
    public var refreshParallelism: Int = DEFAULT_PARALLELISM

    /**
     * How many directories a walk lists at the same time, at most [FileSystemLimits.HARD_CONCURRENCY]; 8 by default.
     *
     * @since 1.0.0
     */
    public var walkParallelism: Int = DEFAULT_PARALLELISM

    /**
     * How many archives stay open at most, at most [FileSystemLimits.HARD_CONCURRENCY]; an archive a stream still
     * reads from is closed only after the stream ended; 64 by default.
     *
     * @since 1.0.0
     */
    public var maxOpenArchives: Int = DEFAULT_MAX_OPEN_ARCHIVES

    /**
     * The ignore rules of every mount; [IgnoreRules.NONE] by default.
     *
     * @since 1.0.0
     */
    public var ignore: IgnoreRules = IgnoreRules.NONE

    /**
     * The limits of every mount that declares none; [FileLimits.DEFAULT] by default.
     *
     * @since 1.0.0
     */
    public var limits: FileLimits = FileLimits.DEFAULT

    /**
     * The backoff of the watchers; [RestartBackoff.DEFAULT] by default.
     *
     * @since 1.0.0
     */
    public var watcherBackoff: RestartBackoff = RestartBackoff.DEFAULT

    /**
     * Where and how much the file system logs; [FileSystemLogging.None] by default, which writes nothing. See
     * [FileSystemLogging] for what is logged; its logger is also handed to the bulkheads and timeouts of every mount,
     * which write to its child `resilience`.
     *
     * @since 2.0.0
     */
    public var logging: FileSystemLogging = FileSystemLogging.None

    /**
     * Declares the mount [scheme], attached when the file system is created.
     *
     * @param scheme the scheme, declared at most once.
     * @param block declares the mount.
     * @since 1.0.0
     */
    public fun mount(scheme: Scheme, block: MountBuilder.() -> Unit) {
        collect(target = mounts, key = scheme.value, builder = MountBuilder(scheme), property = ::mounts, block = block)
    }

    /**
     * Adds [opener] to the openers of archives, asked in the order they were added; at most
     * [FileSystemLimits.MAX_OPENERS].
     *
     * @param opener the opener.
     * @since 1.0.0
     */
    public fun opener(opener: ArchiveOpener) {
        checkOpen()
        openers += opener
    }

    /**
     * Declares the ignore rules of every mount.
     *
     * @param block declares the rules.
     * @since 1.0.0
     */
    public fun ignore(block: IgnoreRulesBuilder.() -> Unit) {
        ignore = nested(IgnoreRulesBuilder(), ::ignore, block) ?: return
    }

    /**
     * Declares the limits of every mount that declares none.
     *
     * @param block declares the limits.
     * @since 1.0.0
     */
    public fun limits(block: FileLimitsBuilder.() -> Unit) {
        limits = nested(FileLimitsBuilder(), ::limits, block) ?: return
    }

    /**
     * Declares where and how much the file system logs.
     *
     * @param block declares the logging.
     * @since 2.0.0
     */
    public fun logging(block: FileSystemLoggingBuilder.() -> Unit) {
        logging = nested(FileSystemLoggingBuilder(), ::logging, block) ?: return
    }

    /**
     * Declares the backoff of the watchers.
     *
     * @param block declares the backoff.
     * @since 1.0.0
     */
    public fun watcherBackoff(block: RestartBackoffBuilder.() -> Unit) {
        watcherBackoff = nested(RestartBackoffBuilder(), ::watcherBackoff, block) ?: return
    }

    override fun assemble(): FileSystemConfiguration = FileSystemConfiguration(this, mounts.values.toList(), openers)

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default of [changeBuffer].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_CHANGE_BUFFER: Int = 256

        /**
         * The default of [chunkSize].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_CHUNK_SIZE: Int = 64 shl 10

        /**
         * The default of [hintCapacity].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_HINT_CAPACITY: Int = 8_192

        /**
         * The default of [maxSnapshotNodes].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_SNAPSHOT_NODES: Int = 500_000

        /**
         * The default of [refreshParallelism] and [walkParallelism].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_PARALLELISM: Int = 8

        /**
         * The default of [maxOpenArchives].
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAX_OPEN_ARCHIVES: Int = 64

        /**
         * The default of [hintDebounce].
         *
         * @since 1.0.0
         */
        public val DEFAULT_HINT_DEBOUNCE: Duration = 50.milliseconds

        /**
         * The default of [hintMaxLatency].
         *
         * @since 1.0.0
         */
        public val DEFAULT_HINT_MAX_LATENCY: Duration = 500.milliseconds
    }
}
