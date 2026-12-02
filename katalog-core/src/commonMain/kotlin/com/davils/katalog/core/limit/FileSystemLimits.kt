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

package com.davils.katalog.core.limit

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * The fixed upper bounds of the file system: the ceilings of the grammars of paths, schemes and globs, which no
 * configuration changes, and the `HARD_*` ceilings that every configurable limit and setting is validated against.
 *
 * Every limit is checked before work that grows with the input; a text or a declaration beyond a limit is refused and
 * never truncated. Raising a limit is a compatible change, lowering one a breaking change.
 *
 * @since 1.0.0
 */
public object FileSystemLimits {
    /**
     * The longest scheme, such as `file` or `memory`.
     *
     * @since 1.0.0
     */
    public const val MAX_SCHEME_LENGTH: Int = 32

    /**
     * The longest name of a path in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_NAME_LENGTH: Int = 1_024

    /**
     * The longest text of a path in UTF-16 code units, the ceiling of [FileLimits.maxPathLength].
     *
     * @since 1.0.0
     */
    public const val MAX_PATH_LENGTH: Int = 32_767

    /**
     * The most names of a path over all its layers, the ceiling of [FileLimits.maxDepth].
     *
     * @since 1.0.0
     */
    public const val MAX_DEPTH: Int = 256

    /**
     * The most layers of a path: the path of the mount and one layer per archive it lies in.
     *
     * @since 1.0.0
     */
    public const val MAX_LAYERS: Int = 8

    /**
     * The longest pattern of a glob in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_GLOB_LENGTH: Int = 1_024

    /**
     * The most `**` segments of one glob.
     *
     * @since 1.0.0
     */
    public const val MAX_GLOB_ANY_DEPTH: Int = 8

    /**
     * The most mounts one file system holds at a time.
     *
     * @since 1.0.0
     */
    public const val MAX_MOUNTS: Int = 64

    /**
     * The most rules of one access declaration.
     *
     * @since 1.0.0
     */
    public const val MAX_ACCESS_RULES: Int = 256

    /**
     * The most names and globs of one declaration of ignore rules, each counted.
     *
     * @since 1.0.0
     */
    public const val MAX_IGNORE_RULES: Int = 256

    /**
     * The longest role an access rule names.
     *
     * @since 1.0.0
     */
    public const val MAX_ROLE_LENGTH: Int = 128

    /**
     * The longest target of a symbolic link in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_LINK_TARGET_LENGTH: Int = 4_096

    /**
     * The most failures one report of a recursive operation lists; further failures are only counted.
     *
     * @since 1.0.0
     */
    public const val MAX_REPORTED_FAILURES: Int = 64

    /**
     * The most archive openers one file system holds.
     *
     * @since 1.0.0
     */
    public const val MAX_OPENERS: Int = 16

    /**
     * The ceiling of [FileLimits.maxFileSize]: one tebibyte.
     *
     * @since 1.0.0
     */
    public const val HARD_MAX_FILE_SIZE: Long = 1L shl 40

    /**
     * The ceiling of [FileLimits.maxEntries].
     *
     * @since 1.0.0
     */
    public const val HARD_MAX_ENTRIES: Int = 1_000_000

    /**
     * The ceiling of [FileLimits.maxOperationEntries].
     *
     * @since 1.0.0
     */
    public const val HARD_MAX_OPERATION_ENTRIES: Int = 10_000_000

    /**
     * The ceiling of [FileLimits.maxOperationBytes]: sixteen tebibytes.
     *
     * @since 1.0.0
     */
    public const val HARD_MAX_OPERATION_BYTES: Long = 1L shl 44

    /**
     * The ceiling of [FileLimits.maxLineLength]: sixteen mebibytes.
     *
     * @since 1.1.0
     */
    public const val HARD_MAX_LINE_LENGTH: Int = 16 shl 20

    /**
     * The most rotated files an appender keeps.
     *
     * @since 1.1.0
     */
    public const val MAX_ROTATED_FILES: Int = 1_000

    /**
     * The ceiling of the number of entries of an archive.
     *
     * @since 1.0.0
     */
    public const val HARD_ARCHIVE_ENTRIES: Int = 10_000_000

    /**
     * The ceiling of the uncompressed bytes of an archive: one tebibyte.
     *
     * @since 1.0.0
     */
    public const val HARD_ARCHIVE_BYTES: Long = 1L shl 40

    /**
     * The ceiling of the compression ratio of an archive.
     *
     * @since 1.0.0
     */
    public const val HARD_COMPRESSION_RATIO: Int = 10_000

    /**
     * The ceiling of the nesting of archives: one layer less than [MAX_LAYERS].
     *
     * @since 1.0.0
     */
    public const val HARD_ARCHIVE_NESTING: Int = MAX_LAYERS - 1

    /**
     * The ceiling of the nodes the snapshot of a file system holds.
     *
     * @since 1.0.0
     */
    public const val HARD_SNAPSHOT_NODES: Int = 10_000_000

    /**
     * The ceiling of the change batches one subscriber may lag behind.
     *
     * @since 1.0.0
     */
    public const val HARD_CHANGE_BUFFER: Int = 65_536

    /**
     * The ceiling of the size of one chunk of a read: sixteen mebibytes.
     *
     * @since 1.0.0
     */
    public const val HARD_CHUNK_SIZE: Int = 16 shl 20

    /**
     * The ceiling of the calls a mount runs at the same time, of the directories a refresh or a walk lists at the
     * same time and of the archives a file system keeps open.
     *
     * @since 1.0.0
     */
    public const val HARD_CONCURRENCY: Int = 1_024

    /**
     * The ceiling of the hints of a watcher that wait to be folded into refreshes.
     *
     * @since 1.0.0
     */
    public const val HARD_HINT_CAPACITY: Int = 65_536

    /**
     * The ceiling of the consecutive failures of a watcher before it gives up.
     *
     * @since 1.0.0
     */
    public const val HARD_RESTART_ATTEMPTS: Int = 1_000

    /**
     * The ceiling of a timeout of a mount, of the wait for a lock and of every delay of a watcher.
     *
     * @since 1.0.0
     */
    public val HARD_TIMEOUT: Duration = 1.hours
}
