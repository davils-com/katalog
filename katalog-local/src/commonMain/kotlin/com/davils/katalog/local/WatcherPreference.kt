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
 * Which watcher reports the changes of the local disk below a root.
 *
 * A watcher only hints that something changed; the file system reads the disk again to learn what. A watcher that
 * cannot cover every directory, because the operating system limits the number of watches, says so instead of
 * staying silent about the directories it misses.
 *
 * @since 1.0.0
 */
public enum class WatcherPreference {
    /**
     * The watcher of the operating system through `DiskDirectory.changes` of `katalog-files`: inotify on Linux,
     * FSEvents on macOS and `ReadDirectoryChangesW` on Windows, natively and on the JVM through the native library of
     * `katalog-files`. Where the backend has no watcher of the operating system, such as Kotlin/Native on macOS, the
     * disk is polled, and the provider logs that fallback once. The default.
     *
     * @since 1.0.0
     */
    Native,

    /**
     * The watch service of the JDK through the backend of `katalog-files` that runs on `java.nio` alone, which polls
     * on systems without a native service. It exists on the JVM only: on Kotlin/Native no watch starts, and
     * [LocalProvider.watch] answers that it is unavailable.
     *
     * @since 1.0.0
     */
    Jdk,

    /**
     * No watcher: changes become visible only when the file system reads the disk again.
     *
     * @since 1.0.0
     */
    Disabled,
}
