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

package com.davils.katalog.core

import com.davils.katalog.core.ignore.IgnoreRules
import com.davils.katalog.core.internal.inDuration
import com.davils.katalog.core.internal.inSetting
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.mount.MountConfiguration
import com.davils.katalog.core.mount.RestartBackoff
import com.davils.katalog.core.provider.ArchiveOpener
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlinx.coroutines.CoroutineScope
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * The declaration of a [FileSystemBuilder], validated before the file system is created.
 *
 * @param builder the builder.
 * @param mounts the declared mounts.
 * @param openers the declared openers.
 * @since 1.0.0
 */
public class FileSystemConfiguration internal constructor(
    builder: FileSystemBuilder,
    mounts: List<MountConfiguration>,
    openers: List<ArchiveOpener>,
) : Validatable {
    /**
     * See [FileSystemBuilder.scope].
     *
     * @since 1.0.0
     */
    public val scope: CoroutineScope = builder.scope

    /**
     * See [FileSystemBuilder.timeSource].
     *
     * @since 1.0.0
     */
    public val timeSource: TimeSource.WithComparableMarks = builder.timeSource

    /**
     * See [FileSystemBuilder.entropy].
     *
     * @since 1.0.0
     */
    public val entropy: Entropy = builder.entropy

    /**
     * See [FileSystemBuilder.tracer].
     *
     * @since 1.0.0
     */
    public val tracer: Tracer = builder.tracer

    /**
     * See [FileSystemBuilder.events].
     *
     * @since 1.0.0
     */
    public val events: EventBus? = builder.events

    /**
     * See [FileSystemBuilder.meters].
     *
     * @since 1.0.0
     */
    public val meters: MeterRegistry? = builder.meters

    /**
     * See [FileSystemBuilder.changeBuffer].
     *
     * @since 1.0.0
     */
    public val changeBuffer: Int = builder.changeBuffer

    /**
     * See [FileSystemBuilder.chunkSize].
     *
     * @since 1.0.0
     */
    public val chunkSize: Int = builder.chunkSize

    /**
     * See [FileSystemBuilder.hintDebounce].
     *
     * @since 1.0.0
     */
    public val hintDebounce: Duration = builder.hintDebounce

    /**
     * See [FileSystemBuilder.hintMaxLatency].
     *
     * @since 1.0.0
     */
    public val hintMaxLatency: Duration = builder.hintMaxLatency

    /**
     * See [FileSystemBuilder.hintCapacity].
     *
     * @since 1.0.0
     */
    public val hintCapacity: Int = builder.hintCapacity

    /**
     * See [FileSystemBuilder.maxSnapshotNodes].
     *
     * @since 1.0.0
     */
    public val maxSnapshotNodes: Int = builder.maxSnapshotNodes

    /**
     * See [FileSystemBuilder.refreshParallelism].
     *
     * @since 1.0.0
     */
    public val refreshParallelism: Int = builder.refreshParallelism

    /**
     * See [FileSystemBuilder.walkParallelism].
     *
     * @since 1.0.0
     */
    public val walkParallelism: Int = builder.walkParallelism

    /**
     * See [FileSystemBuilder.maxOpenArchives].
     *
     * @since 1.0.0
     */
    public val maxOpenArchives: Int = builder.maxOpenArchives

    /**
     * See [FileSystemBuilder.ignore].
     *
     * @since 1.0.0
     */
    public val ignore: IgnoreRules = builder.ignore

    /**
     * See [FileSystemBuilder.limits].
     *
     * @since 1.0.0
     */
    public val limits: FileLimits = builder.limits

    /**
     * See [FileSystemBuilder.watcherBackoff].
     *
     * @since 1.0.0
     */
    public val watcherBackoff: RestartBackoff = builder.watcherBackoff

    /**
     * See [FileSystemBuilder.logging].
     *
     * @since 2.0.0
     */
    public val logging: FileSystemLogging = builder.logging

    /**
     * The declared mounts, in the order they were declared.
     *
     * @since 1.0.0
     */
    public val mounts: List<MountConfiguration> = mounts.immutableList()

    /**
     * The declared openers, in the order they are asked.
     *
     * @since 1.0.0
     */
    public val openers: List<ArchiveOpener> = openers.immutableList()

    override fun ValidationScope.validate() {
        inSetting(property = ::changeBuffer, value = changeBuffer, ceiling = FileSystemLimits.HARD_CHANGE_BUFFER)
        inSetting(property = ::chunkSize, value = chunkSize, ceiling = FileSystemLimits.HARD_CHUNK_SIZE)
        inSetting(property = ::hintCapacity, value = hintCapacity, ceiling = FileSystemLimits.HARD_HINT_CAPACITY)
        inSetting(
            property = ::maxSnapshotNodes,
            value = maxSnapshotNodes,
            ceiling = FileSystemLimits.HARD_SNAPSHOT_NODES,
        )
        inSetting(
            property = ::refreshParallelism,
            value = refreshParallelism,
            ceiling = FileSystemLimits.HARD_CONCURRENCY,
        )
        inSetting(property = ::walkParallelism, value = walkParallelism, ceiling = FileSystemLimits.HARD_CONCURRENCY)
        inSetting(property = ::maxOpenArchives, value = maxOpenArchives, ceiling = FileSystemLimits.HARD_CONCURRENCY)
        inDuration(::hintDebounce, hintDebounce)
        inDuration(::hintMaxLatency, hintMaxLatency)
        if (hintMaxLatency < hintDebounce) {
            fail(::hintMaxLatency, "must not be shorter than the debounce", FileSystemViolationCodes.INVALID_DURATION)
        }
        val needed = limits.maxEntries.toLong() + FileSystemLimits.MAX_MOUNTS
        if (maxSnapshotNodes < needed) {
            fail(
                ::maxSnapshotNodes,
                "must hold one listing and every root, at least $needed",
                FileSystemViolationCodes.INVALID_SETTING,
            )
        }
        if (openers.size > FileSystemLimits.MAX_OPENERS) {
            fail(
                ::openers,
                "holds more than ${FileSystemLimits.MAX_OPENERS} openers",
                FileSystemViolationCodes.TOO_MANY,
            )
        }
        if (mounts.size > FileSystemLimits.MAX_MOUNTS) {
            fail(::mounts, "holds more than ${FileSystemLimits.MAX_MOUNTS} mounts", FileSystemViolationCodes.TOO_MANY)
        }
    }

    override fun toString(): String =
        "FileSystemConfiguration(mounts=${mounts.map { mount -> mount.scheme }}, openers=${openers.size}, " +
            "maxSnapshotNodes=$maxSnapshotNodes)"
}
