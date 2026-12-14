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

package com.davils.katalog.core.provider

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString

/**
 * The service provider interface of a mount: what a store of files, such as the memory, the local disk, an archive or
 * the storage of a browser, offers to a file system of Katalog.
 *
 * Every provider reads; what else it can do it declares by implementing the capability interfaces
 * [WritableProvider], [AppendableProvider], [MovableProvider], [LockableProvider], [WatchableProvider],
 * [LinkProvider] and [PermissionProvider], which [ProviderCapability.of] reads.
 *
 * The contract every provider keeps, which the provider contract of `katalog-testing` checks:
 *
 * - Paths are relative to the root of the provider and already normalised; a provider never resolves a path to
 *   anything outside its root and reports an attempt, such as through a symbolic link, as
 *   [FileFailure.ConfinementBreach].
 * - Expected outcomes are values: a missing entry is [FileFailure.NotFound], a directory read as a file
 *   [FileFailure.WrongKind]. A provider may throw for an unexpected fault; the file system contains it.
 * - Calls are safe from several coroutines at once and cancellable; a cancelled call leaves no partial change.
 * - Listings never show names reserved by [ReservedNames.isStaging].
 * - After [close], every call answers [FileFailure.Unavailable]; closing twice does nothing.
 *
 * The file system calls a provider only through the timeout and the bulkhead of its mount, inside the coroutine
 * context of the caller.
 *
 * @since 1.0.0
 */
public interface FileProvider {
    /**
     * Returns the attributes of the entry at [path], without following a symbolic link.
     *
     * @param path the entry; the root for the root of the provider, which is a directory.
     * @return the attributes, or [FileFailure.NotFound].
     * @since 1.0.0
     */
    public suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes>

    /**
     * Returns the entries directly below the directory at [path], in any order.
     *
     * @param path the directory.
     * @return the entries, [FileFailure.NotFound] or [FileFailure.WrongKind] for an entry that is no directory.
     * @since 1.0.0
     */
    public suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>>

    /**
     * Returns a cold flow of the content of the file at [path], from [offset] on and at most [length] bytes, in
     * chunks of at most [chunkSize] bytes.
     *
     * A range beyond the end of the file is clamped: an [offset] past the end gives no chunk. A failure, such as
     * [FileFailure.NotFound] or [FileFailure.WrongKind] for a directory, is the first and only element. The flow
     * reads lazily, as it is collected, so the file system can stop it at a limit; an archive reads its content
     * through this ranged read without loading the whole file.
     *
     * @param path the file.
     * @param offset the first byte to read, not negative.
     * @param length the most bytes to read, or `null` for the rest of the file.
     * @param chunkSize the most bytes of one chunk, positive.
     * @return the chunks.
     * @since 1.0.0
     */
    public fun read(path: RelativePath, offset: Long, length: Long?, chunkSize: Int): Flow<ProviderResult<ByteString>>

    /**
     * Releases what the provider holds; afterwards every call answers [FileFailure.Unavailable].
     *
     * @since 1.0.0
     */
    public suspend fun close()
}
