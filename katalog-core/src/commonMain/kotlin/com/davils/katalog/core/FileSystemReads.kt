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

package com.davils.katalog.core

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.file.getOrNull
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.path.Path
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.append
import kotlinx.io.bytestring.buildByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString

/**
 * Tells whether an entry is at [path].
 *
 * @param path the path.
 * @return `true` or `false`, or a failure other than [FileFailure.NotFound].
 * @since 1.0.0
 */
public suspend fun FileSystem.exists(path: Path): FileResult<Boolean> = when (val found = stat(path)) {
    is FileResult.Success -> FileResult.Success(true)
    is FileResult.Failure -> FileResult.Success(false).takeIf { found.failure == FileFailure.NotFound } ?: found
}

/**
 * Reads the content of the file at [path], from [offset] on and at most [length] bytes, into memory; at most
 * [FileLimits.maxFileSize] bytes.
 *
 * @param path the file.
 * @param offset the first byte, not negative; 0 by default.
 * @param length the most bytes, or `null` for the rest of the file; `null` by default.
 * @return the bytes, or the first failure.
 * @throws IllegalArgumentException if [offset] or [length] is negative.
 * @since 1.0.0
 */
public suspend fun FileSystem.readBytes(path: Path, offset: Long = 0L, length: Long? = null): FileResult<ByteString> {
    val chunks = mutableListOf<ByteString>()
    val collected = read(path, offset, length).onEach { chunk -> chunk.getOrNull()?.let { found -> chunks += found } }
    val failure = collected.filterIsInstance<FileResult.Failure>().firstOrNull()
    return failure ?: FileResult.Success(buildByteString { chunks.forEach { chunk -> append(chunk) } })
}

/**
 * Reads the content of the file at [path] as UTF-8; at most [FileLimits.maxFileSize] bytes. Malformed sequences are
 * replaced.
 *
 * @param path the file.
 * @return the text, or the failure.
 * @since 1.0.0
 */
public suspend fun FileSystem.readText(path: Path): FileResult<String> = when (val read = readBytes(path)) {
    is FileResult.Success -> FileResult.Success(read.value.decodeToString())
    is FileResult.Failure -> read
}

/**
 * Writes [bytes] to the file at [path]; see [FileSystem.write].
 *
 * @param path the file.
 * @param bytes the content.
 * @param mode how the old content is treated; [WriteMode.Replace] by default.
 * @param ifUnchanged the stamp the file must still have, or `null`; `null` by default.
 * @return the attributes of the written file, or the failure.
 * @since 1.0.0
 */
public suspend fun FileSystem.write(
    path: Path,
    bytes: ByteString,
    mode: WriteMode = WriteMode.Replace,
    ifUnchanged: ModificationStamp? = null,
): FileResult<FileAttributes> = write(path = path, chunks = flowOf(bytes), mode = mode, ifUnchanged = ifUnchanged)

/**
 * Writes [text] as UTF-8 to the file at [path]; see [FileSystem.write].
 *
 * @param path the file.
 * @param text the content.
 * @param mode how the old content is treated; [WriteMode.Replace] by default.
 * @param ifUnchanged the stamp the file must still have, or `null`; `null` by default.
 * @return the attributes of the written file, or the failure.
 * @since 1.0.0
 */
public suspend fun FileSystem.writeText(
    path: Path,
    text: String,
    mode: WriteMode = WriteMode.Replace,
    ifUnchanged: ModificationStamp? = null,
): FileResult<FileAttributes> = write(
    path = path,
    bytes = text.encodeToByteString(),
    mode = mode,
    ifUnchanged = ifUnchanged,
)
