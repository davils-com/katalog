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

/**
 * The upper bounds that every operation on the local disk is held to.
 *
 * Every limit is checked before work that grows with the input or with what the disk holds; what lies beyond a limit
 * is refused, never truncated silently. Raising a limit is a compatible change, lowering one a breaking change.
 *
 * @since 1.0.0
 */
public object LocalLimits {
    /**
     * The most links one operation follows before it gives up, the limit of Linux.
     *
     * @since 1.0.0
     */
    public const val MAX_LINK_HOPS: Int = 40

    /**
     * The most names of a path below a root.
     *
     * @since 1.0.0
     */
    public const val MAX_DEPTH: Int = 256

    /**
     * The longest target of a link, in UTF-16 code units.
     *
     * @since 1.0.0
     */
    public const val MAX_LINK_TARGET_LENGTH: Int = 4_096

    /**
     * The most entries a directory may hold to be listed.
     *
     * @since 1.0.0
     */
    public const val MAX_DIRECTORY_ENTRIES: Int = 100_000

    /**
     * The most bytes one ranged read returned up to 1.1.0. Since 2.0.0 the provider streams a ranged read in chunks
     * of the size the file system asks for, never holding more than one at a time, and no longer reads it.
     *
     * @since 1.0.0
     */
    public const val MAX_READ_LENGTH: Int = 64 * 1_024 * 1_024

    /**
     * The most files one mount holds locks on at the same time.
     *
     * @since 1.0.0
     */
    public const val MAX_LOCKS: Int = 1_024

    /**
     * The most streams one mount keeps open at the same time, readers and staged writes together.
     *
     * @since 1.0.0
     */
    public const val MAX_OPEN_STREAMS: Int = 4_096

    /**
     * The most directories a watcher watches below one root, and the most entries one walk, copy or deletion of a tree
     * of the disk of the provider visits.
     *
     * A watch that passes it, when it starts or when a new directory appears later, fails, and the hints of
     * [LocalProvider.watch] end with that failure instead of missing changes silently. A file system restarts the
     * watcher with its backoff and lists the mount again; while the tree stays too large, it gives up, reports the
     * watcher as failed and its health as degraded, and changes below the mount are seen only by an explicit
     * refresh. A watcher that watches a tree with one handle of the operating system, FSEvents on macOS and
     * `ReadDirectoryChangesW` on Windows through the native library of the JVM, is not bounded by it.
     *
     * @since 1.0.0
     */
    public const val MAX_WATCHED_DIRECTORIES: Int = 8_192

    /**
     * The size of the buffer a native watcher fills with the changes of the operating system, in bytes. Since 2.0.0
     * the watchers of `katalog-files` size their buffers themselves and the provider no longer reads it.
     *
     * @since 1.0.0
     */
    public const val WATCH_BUFFER_BYTES: Int = 1_024 * 1_024

    /**
     * The longest grace period for which a staging file left behind by a crash is kept before it is removed, in
     * hours.
     *
     * @since 1.0.0
     */
    public const val MAX_STAGING_GRACE_HOURS: Int = 24 * 30
}
