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
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString

/**
 * A provider that writes files and creates and deletes entries.
 *
 * @since 1.0.0
 */
public interface WritableProvider : FileProvider {
    /**
     * Writes the content [chunks] gives to the file at [path], creating the directories above it.
     *
     * A write is atomic: readers see the old content or the new one, never a part, and a write that fails or is
     * cancelled leaves the file as it was. The file may grow to at most [maxSize] bytes, the content an append keeps
     * included; a provider stops collecting [chunks] once the limit is passed and answers
     * [FileFailure.LimitExceeded] with [FileLimit.FileSize]. The file system counts the bytes as well and ends the
     * flow with an exception once [maxSize] is passed, so a provider never receives more; it lets that exception and
     * every other exception of [chunks] pass.
     *
     * @param path the file.
     * @param chunks the content, collected once.
     * @param mode how the old content is treated.
     * @param maxSize the most bytes the file may have after the write.
     * @return the attributes of the written file, [FileFailure.AlreadyExists] for [WriteMode.CreateNew] over an
     * entry, or [FileFailure.WrongKind] where a directory is.
     * @since 1.0.0
     */
    public suspend fun write(
        path: RelativePath,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<FileAttributes>

    /**
     * Creates the directory at [path] and the directories above it; a directory that is already there is no
     * failure.
     *
     * @param path the directory.
     * @return the attributes of the directory, or [FileFailure.WrongKind] where a file is.
     * @since 1.0.0
     */
    public suspend fun createDirectory(path: RelativePath): ProviderResult<FileAttributes>

    /**
     * Deletes the entry at [path]; a directory must be empty.
     *
     * @param path the entry; never the root.
     * @return success, [FileFailure.NotFound] or [FileFailure.NotEmpty].
     * @since 1.0.0
     */
    public suspend fun delete(path: RelativePath): ProviderResult<Unit>
}
