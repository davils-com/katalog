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

package com.davils.katalog.core.append

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.internal.append.AppendSession
import com.davils.katalog.core.path.Path
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

/**
 * A file opened for appending, as a log needs, until [close]; opened by
 * [com.davils.katalog.core.appender].
 *
 * Every append writes only its own bytes to the end of the file, in one call, so appends of other appenders, also of
 * other processes where the provider can promise it, never land inside it. An append is bounded by the timeout of the
 * mount and takes a place of its bulkhead only while it runs; an open appender holds none. A file never grows past
 * the `maxFileSize` of the mount: without a [Rotation], such an append fails with [FileFailure.LimitExceeded] and
 * writes nothing.
 *
 * Appends are weaker than a write: a crash can lose what was not flushed and can leave the last append cut, but never
 * touches what was flushed before. When an append is flushed is declared by its [FlushPolicy].
 *
 * An appender is safe to use from several coroutines at once; its appends run one after another. Every call after
 * [close], and after the file system was closed, fails with [FileFailure.Unavailable].
 *
 * @since 1.1.0
 */
public class Appender internal constructor(private val session: AppendSession) {
    /**
     * The file.
     *
     * @since 1.1.0
     */
    public val path: Path get() = session.path

    /**
     * The declaration of the appender.
     *
     * @since 1.1.0
     */
    public val configuration: AppenderConfiguration get() = session.configuration

    /**
     * The bytes of the current file as far as the appender knows them, or `0` while no file is open after a failed
     * rotation.
     *
     * @since 1.1.0
     */
    public val size: Long get() = session.size

    /**
     * Whether [close] was called.
     *
     * @since 1.1.0
     */
    public val isClosed: Boolean get() = session.isClosed

    /**
     * Appends [bytes] to the file.
     *
     * @param bytes the bytes.
     * @return success, or the failure, such as [FileFailure.LimitExceeded] past the `maxFileSize` of the mount.
     * @since 1.1.0
     */
    public suspend fun append(bytes: ByteString): FileResult<Unit> = session.append(bytes)

    /**
     * Appends [text] to the file as UTF-8, as it is.
     *
     * @param text the text.
     * @return success, or the failure.
     * @since 1.1.0
     */
    public suspend fun appendText(text: String): FileResult<Unit> = session.append(text.encodeToByteString())

    /**
     * Appends [line] and a line break to the file as UTF-8.
     *
     * A line must not hold a line break or another control character but the tab, so that a value from input cannot
     * forge a line of its own; use [appendText] for text that is meant to span lines.
     *
     * @param line the line, without its line break.
     * @return success, or the failure, such as [FileFailure.LimitExceeded] for a line of more than the `maxLineLength`
     * bytes of the mount.
     * @throws IllegalArgumentException if [line] holds a line break, another control character or a lone surrogate.
     * @since 1.1.0
     */
    public suspend fun appendLine(line: String): FileResult<Unit> = session.appendLine(line)

    /**
     * Makes everything appended so far durable and visible to readers.
     *
     * @return success, or the failure.
     * @since 1.1.0
     */
    public suspend fun flush(): FileResult<Unit> = session.flush()

    /**
     * Flushes the file and releases it; closing again does nothing and succeeds.
     *
     * @return success, or why the last flush failed; the appender is closed either way.
     * @since 1.1.0
     */
    public suspend fun close(): FileResult<Unit> = session.close()

    /**
     * Returns the appender with its path, size and whether it is closed.
     *
     * @return the appender.
     * @since 1.1.0
     */
    override fun toString(): String = session.toString()
}
