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

package com.davils.katalog.files

/**
 * What a [Disk] was doing when it failed, as [FileException.operation] tells.
 *
 * @since 2.0.0
 */
public enum class FileOperation {
    /**
     * Reading content: a whole file, its lines, a source, a comparison or following a file.
     *
     * @since 2.0.0
     */
    Read,

    /**
     * Writing a whole file, atomically by default.
     *
     * @since 2.0.0
     */
    Write,

    /**
     * Writing at the end of a file.
     *
     * @since 2.0.0
     */
    Append,

    /**
     * Reading, changing and replacing a file under its lock with [DiskFile.update].
     *
     * @since 2.0.0
     */
    Update,

    /**
     * Creating a file, a directory or a temporary entry.
     *
     * @since 2.0.0
     */
    Create,

    /**
     * Deleting an entry, the content of a directory or a tree.
     *
     * @since 2.0.0
     */
    Delete,

    /**
     * Copying a file, a link or a tree.
     *
     * @since 2.0.0
     */
    Copy,

    /**
     * Moving or renaming an entry.
     *
     * @since 2.0.0
     */
    Move,

    /**
     * Mirroring a tree with [DiskDirectory.syncTo].
     *
     * @since 2.0.0
     */
    Mirror,

    /**
     * Creating or reading a symbolic or hard link.
     *
     * @since 2.0.0
     */
    Link,

    /**
     * Listing a directory.
     *
     * @since 2.0.0
     */
    List,

    /**
     * Walking, searching or measuring a tree.
     *
     * @since 2.0.0
     */
    Walk,

    /**
     * Asking about an entry: whether it exists, its information, its access, its real path.
     *
     * @since 2.0.0
     */
    Inspect,

    /**
     * Changing the permissions, the times, the owner or the attributes of an entry.
     *
     * @since 2.0.0
     */
    Change,

    /**
     * Opening a channel or confining a directory, or an operation of an open channel.
     *
     * @since 2.0.0
     */
    Open,

    /**
     * Taking or releasing a lock.
     *
     * @since 2.0.0
     */
    Lock,

    /**
     * Watching changes.
     *
     * @since 2.0.0
     */
    Watch,

    /**
     * Finding a directory of the system or a file store, such as [Disk.home] or [Disk.store].
     *
     * @since 2.0.0
     */
    Locate,

    /**
     * Creating the [Disk] itself.
     *
     * @since 2.0.0
     */
    Configure,
}
