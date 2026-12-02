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

import com.davils.katalog.core.file.FileFailure
import kotlinx.io.bytestring.ByteString

/**
 * A file an [AppendableProvider] opened for appending, until [close].
 *
 * A file system calls a channel from one coroutine at a time. A provider never blocks a thread while it waits and
 * answers [FileFailure.Unavailable] to every call after [close] and after the provider was closed.
 *
 * @since 1.1.0
 */
public interface AppendChannel {
    /**
     * The bytes of the file as far as the channel knows them: its size when it was opened plus every byte appended
     * since.
     *
     * @since 1.1.0
     */
    public val size: Long

    /**
     * Whether [close] was called.
     *
     * @since 1.1.0
     */
    public val isClosed: Boolean

    /**
     * Appends [bytes] to the end of the file in one call, so that appends of other channels on the same file, also of
     * other processes where the provider can promise it, never land inside them.
     *
     * The bytes may stay buffered until [flush]. An append that fails writes nothing the provider knows of.
     *
     * @param bytes the bytes; may be empty.
     * @return success, or the failure, such as [FileFailure.LimitExceeded] when the storage is full.
     * @since 1.1.0
     */
    public suspend fun append(bytes: ByteString): ProviderResult<Unit>

    /**
     * Makes every byte appended so far durable and visible to readers, as far as the storage allows.
     *
     * @return success, or the failure.
     * @since 1.1.0
     */
    public suspend fun flush(): ProviderResult<Unit>

    /**
     * Flushes the channel and releases the file; closing again must do nothing and succeed.
     *
     * @return success, or why the last flush failed; the channel is closed either way.
     * @since 1.1.0
     */
    public suspend fun close(): ProviderResult<Unit>
}
