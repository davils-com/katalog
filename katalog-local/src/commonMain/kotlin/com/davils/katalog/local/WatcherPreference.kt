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
     * The watcher of the backend of the disk through `DiskDirectory.changes` of `katalog-files`. On the JVM with the
     * native library of `katalog-files` it is inotify on Linux, FSEvents on macOS and `ReadDirectoryChangesW` on
     * Windows; on the JVM without it, the watch service of the JDK on Linux and polling on macOS, while on Windows the
     * provider refuses to run without the native library at all. On Kotlin/Native it is inotify on Linux, and the disk
     * is polled on macOS and Windows. Wherever the disk is polled, the provider logs that fallback once. The default.
     *
     * @since 1.0.0
     */
    Native,

    /**
     * The watch service of the JDK through the backend of `katalog-files` that runs on `java.nio` alone, which polls
     * on systems without a native service, such as macOS. It exists on the JVM only: on Kotlin/Native no watch
     * starts, and [LocalProvider.watch] answers that it is unavailable. It changes only the watcher: the operations of
     * the provider still need a disk that confines access, so on Windows the provider needs the native library of
     * `katalog-files` with this watcher too.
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
