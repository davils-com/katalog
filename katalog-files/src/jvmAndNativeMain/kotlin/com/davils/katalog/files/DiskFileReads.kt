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

import com.davils.katalog.files.internal.disk.Following
import com.davils.katalog.files.internal.disk.HandleSource
import com.davils.katalog.files.internal.disk.Reading
import com.davils.katalog.files.internal.disk.Texts
import com.davils.katalog.files.internal.disk.orNullIfMissing
import com.davils.katalog.files.internal.disk.orThrow
import com.davils.kore.core.size.DataSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.io.Source
import kotlinx.io.buffered

/**
 * Reads the whole file as bytes.
 *
 * The read is bounded by [DiskLimits.maxReadSize]: a longer file is refused before anything is read, and a file that
 * grows beyond it while it is read is refused as well.
 *
 * @return the content.
 * @throws FileException if the file is missing, with [FileError.NotFound], is longer than the limit, with
 * [FileError.LimitExceeded], or cannot be read, all with [FileOperation.Read].
 * @since 2.0.0
 */
public suspend fun DiskFile.readBytes(): ByteArray = spot.run(FileOperation.Read) { Reading.bytes(spot) }

/**
 * Reads the whole file as bytes, or returns `null` when it is missing.
 *
 * @return the content, or `null`.
 * @throws FileException if the file is longer than [DiskLimits.maxReadSize] or cannot be read for another reason,
 * with [FileOperation.Read].
 * @since 2.0.0
 */
public suspend fun DiskFile.readBytesOrNull(): ByteArray? =
    spot.run(FileOperation.Read) { Reading.bytes(spot).orNullIfMissing() }

/**
 * Reads the whole file as UTF-8 text, bounded by [DiskLimits.maxReadSize].
 *
 * @return the text.
 * @throws FileException if the file is missing, with [FileError.NotFound], is no valid UTF-8, with
 * [FileError.MalformedText], is longer than the limit, with [FileError.LimitExceeded], or cannot be read, all with
 * [FileOperation.Read].
 * @since 2.0.0
 */
public suspend fun DiskFile.readText(): String = spot.run(FileOperation.Read) { Reading.text(spot) }

/**
 * Reads the whole file as UTF-8 text, or returns `null` when it is missing.
 *
 * @return the text, or `null`.
 * @throws FileException if the file is no valid UTF-8, is longer than [DiskLimits.maxReadSize] or cannot be read for
 * another reason, with [FileOperation.Read].
 * @since 2.0.0
 */
public suspend fun DiskFile.readTextOrNull(): String? =
    spot.run(FileOperation.Read) { Reading.text(spot).orNullIfMissing() }

/**
 * Reads the whole file as UTF-8 text, or returns what [fallback] makes when it is missing:
 * `readTextOr { "defaults: true" }`.
 *
 * @param fallback makes the text of a missing file.
 * @return the text or the fallback.
 * @throws FileException if the file is no valid UTF-8, is longer than [DiskLimits.maxReadSize] or cannot be read for
 * another reason, with [FileOperation.Read].
 * @since 2.0.0
 */
public suspend fun DiskFile.readTextOr(fallback: () -> String): String = readTextOrNull() ?: fallback()

/**
 * Reads the whole file as UTF-8 text and splits it into lines at `\n`, `\r\n` and a lone `\r`; a line break at the
 * end starts no further line.
 *
 * @return the lines.
 * @throws FileException as [readText] does.
 * @since 2.0.0
 */
public suspend fun DiskFile.readLines(): List<String> = Texts.lines(readText())

/**
 * Reads the file line by line as UTF-8 text, without holding more than one line, for files of any length.
 *
 * Lines end at `\n`, `\r\n` and a lone `\r`. The file is opened when the flow is collected and closed when it
 * completes, fails or is cancelled.
 *
 * @return the cold flow of lines.
 * @throws FileException when collected, if the file is missing, a line is longer than [DiskLimits.maxLineLength],
 * with [FileError.LimitExceeded], a line is no valid UTF-8, with [FileError.MalformedText], or the file cannot be
 * read, all with [FileOperation.Read].
 * @since 2.0.0
 */
public fun DiskFile.lines(): Flow<String> = Following.lines(spot)

/**
 * Reads the file through a buffered kotlinx-io [Source] that [block] receives, for binary formats and large files:
 * `read { source -> source.readInt() }`.
 *
 * The source is closed when [block] returns; it must not escape. [block] runs in [DiskConfiguration.context] and may
 * block it with its reads.
 *
 * @param T the type of the result.
 * @param block reads from the source.
 * @return what [block] returns.
 * @throws FileException if the file is missing or a read fails, with [FileOperation.Read]; [block] throws what it
 * throws, such as `kotlinx.io.EOFException`.
 * @since 2.0.0
 */
public suspend fun <T> DiskFile.read(block: (Source) -> T): T = withContext(disk.configuration.context) {
    val handle = Reading.opened(spot).orThrow(path, FileOperation.Read)
    val source = HandleSource(handle, path).buffered()
    source.use(block)
}

/**
 * Returns the length of the file.
 *
 * @return the length.
 * @throws FileException if the file is missing or cannot be read, with [FileOperation.Inspect].
 * @since 2.0.0
 */
public suspend fun DiskFile.size(): DataSize = info().size

/**
 * Tells whether this file and [other] have the same content, the counterpart of `Files.mismatch(...) == -1L`.
 *
 * @param other the other file.
 * @return whether the contents are equal.
 * @throws FileException if either file is missing or cannot be read, with [FileOperation.Read].
 * @since 2.0.0
 */
public suspend fun DiskFile.contentEquals(other: DiskFile): Boolean = firstDifference(other) == null

/**
 * Returns the position of the first byte in which this file and [other] differ, the counterpart of `Files.mismatch`.
 *
 * @param other the other file.
 * @return the position of the first difference, the length of the shorter file when one is a prefix of the other, or
 * `null` when the contents are equal.
 * @throws FileException if either file is missing or cannot be read, with [FileOperation.Read].
 * @since 2.0.0
 */
public suspend fun DiskFile.firstDifference(other: DiskFile): Long? =
    spot.run(FileOperation.Read) { Reading.firstDifference(first = spot, second = other.spot) }
