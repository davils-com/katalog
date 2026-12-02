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

/**
 * Which limit an operation ran into, named by [com.davils.katalog.core.file.FileFailure.LimitExceeded].
 *
 * @since 1.0.0
 */
public enum class FileLimit {
    /**
     * [FileLimits.maxFileSize], on a read, a write or an append.
     *
     * @since 1.0.0
     */
    FileSize,

    /**
     * [FileLimits.maxEntries], the entries of one listing.
     *
     * @since 1.0.0
     */
    Entries,

    /**
     * [FileLimits.maxDepth], the names of a path.
     *
     * @since 1.0.0
     */
    Depth,

    /**
     * [FileLimits.maxPathLength], the text of a path.
     *
     * @since 1.0.0
     */
    PathLength,

    /**
     * [FileLimits.maxOperationEntries], the entries one recursive operation visits.
     *
     * @since 1.0.0
     */
    OperationEntries,

    /**
     * [FileLimits.maxOperationBytes], the bytes one recursive operation copies.
     *
     * @since 1.0.0
     */
    OperationBytes,

    /**
     * [FileSystemLimits.MAX_LINK_TARGET_LENGTH], the target of a symbolic link.
     *
     * @since 1.0.0
     */
    LinkTarget,

    /**
     * [ArchiveLimits.maxEntries], the entries of an archive.
     *
     * @since 1.0.0
     */
    ArchiveEntries,

    /**
     * [ArchiveLimits.maxUncompressedBytes], the uncompressed bytes of an archive.
     *
     * @since 1.0.0
     */
    ArchiveUncompressedBytes,

    /**
     * [ArchiveLimits.maxCompressionRatio], the ratio of an entry of an archive.
     *
     * @since 1.0.0
     */
    ArchiveCompressionRatio,

    /**
     * [ArchiveLimits.maxNesting], archives inside archives.
     *
     * @since 1.0.0
     */
    ArchiveNesting,

    /**
     * The space of the storage under a mount, as the operating system or the browser reports it: the device is full
     * or the quota of the user is used up. No limit of Katalog declares it; `actual` counts the bytes the operation
     * tried to write and `allowed` the bytes that fit, both as far as the provider knows them and `0` otherwise. A
     * write that runs out of space discards what it staged, so the old content stays.
     *
     * @since 1.0.0
     */
    StorageSpace,

    /**
     * [FileLimits.maxLineLength], one line that is read or appended.
     *
     * @since 1.1.0
     */
    LineLength,
}
