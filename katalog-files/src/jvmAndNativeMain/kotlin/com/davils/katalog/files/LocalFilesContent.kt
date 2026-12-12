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

import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.StagingNames
import com.davils.katalog.files.internal.disk.Texts
import com.davils.katalog.files.internal.disk.Transfers
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.lineSeparator
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.using

private val DEFAULT_WRITE: Set<OpenOption> = setOf(OpenOption.Write, OpenOption.Create, OpenOption.Truncate)

/**
 * Reads the whole file at [path], the counterpart of `Files.readAllBytes`.
 *
 * @param path the path of the file; a link is followed.
 * @return the content, or [FileError.LimitExceeded] for a file longer than [LocalFilesConfiguration.maxReadSize],
 * checked before the content is read and again while it is read, should the file grow.
 * @since 2.0.0
 */
public suspend fun LocalFiles.readBytes(path: FilePath): FilesResult<ByteArray> = performed(path) {
    located(path) { parent, name ->
        parent.openFile(name, OpenRequest.read(isFollowingLinks = true)).then { handle ->
            handle.using { Transfers.readAll(it, configuration.maxReadSize) }
        }
    }
}

/**
 * Reads the whole file at [path] as UTF-8 text, the counterpart of `Files.readString`.
 *
 * @param path the path of the file; a link is followed.
 * @return the text, [FileError.MalformedText] for content that is no UTF-8, or [FileError.LimitExceeded] as for
 * [readBytes].
 * @since 2.0.0
 */
public suspend fun LocalFiles.readText(path: FilePath): FilesResult<String> = when (val read = readBytes(path)) {
    is FilesResult.Success -> performed(path) { Texts.decoded(read.value) }
    is FilesResult.Failure -> read
}

/**
 * Reads the whole file at [path] as UTF-8 lines, the counterpart of `Files.readAllLines`: a line ends at a line feed,
 * a carriage return or both, and a break at the end adds no empty line.
 *
 * @param path the path of the file; a link is followed.
 * @return the lines, or the failures of [readText].
 * @since 2.0.0
 */
public suspend fun LocalFiles.readLines(path: FilePath): FilesResult<List<String>> = readText(path).map(Texts::lines)

/**
 * Writes [bytes] to the file at [path], the counterpart of `Files.write`; every byte is written before it returns.
 *
 * @param path the path of the file.
 * @param bytes the content.
 * @param options how the file is opened; by default it is created or cut to nothing. [OpenOption.Write] is always
 * added.
 * @param permissions the POSIX permissions of a file the call creates, or `null` for the default of the process.
 * @return a success or the failure, after which the file may hold part of the content.
 * @since 2.0.0
 */
public suspend fun LocalFiles.writeBytes(
    path: FilePath,
    bytes: ByteArray,
    options: Set<OpenOption> = DEFAULT_WRITE,
    permissions: Set<PosixPermission>? = null,
): FilesResult<Unit> {
    val request = OpenRequest.of(options + OpenOption.Write, permissions)
    return performed(path) {
        located(path) { parent, name ->
            parent.openFile(name, request).then { handle ->
                handle.using { opened ->
                    Transfers.written(to = opened, position = 0, source = bytes, isAppending = request.isAppending)
                }
            }
        }
    }
}

/**
 * Writes [text] as UTF-8 to the file at [path], the counterpart of `Files.writeString`.
 *
 * @param path the path of the file.
 * @param text the content.
 * @param options how the file is opened, as for [writeBytes].
 * @param permissions the POSIX permissions of a file the call creates.
 * @return a success, or [FileError.MalformedText] for text with an unpaired surrogate.
 * @since 2.0.0
 */
public suspend fun LocalFiles.writeText(
    path: FilePath,
    text: String,
    options: Set<OpenOption> = DEFAULT_WRITE,
    permissions: Set<PosixPermission>? = null,
): FilesResult<Unit> = when (val encoded = performed(path) { Texts.encoded(text) }) {
    is FilesResult.Success -> writeBytes(
        path = path,
        bytes = encoded.value,
        options = options,
        permissions = permissions,
    )

    is FilesResult.Failure -> encoded
}

/**
 * Writes [lines] as UTF-8 to the file at [path], each followed by the line break of the system, the counterpart of
 * `Files.write` with lines.
 *
 * @param path the path of the file.
 * @param lines the lines.
 * @param options how the file is opened, as for [writeBytes].
 * @return a success or the failure.
 * @since 2.0.0
 */
public suspend fun LocalFiles.writeLines(
    path: FilePath,
    lines: List<String>,
    options: Set<OpenOption> = DEFAULT_WRITE,
): FilesResult<Unit> {
    val separator = style.lineSeparator
    val text = lines.joinToString(separator = "") { line -> line + separator }
    return writeText(path = path, text = text, options = options)
}

/**
 * Writes [bytes] at the end of the file at [path], creating it if it is missing.
 *
 * @param path the path of the file.
 * @param bytes the content to add.
 * @return a success or the failure.
 * @since 2.0.0
 */
public suspend fun LocalFiles.appendBytes(path: FilePath, bytes: ByteArray): FilesResult<Unit> =
    writeBytes(path = path, bytes = bytes, options = setOf(OpenOption.Append, OpenOption.Create))

/**
 * Writes [text] as UTF-8 at the end of the file at [path], creating it if it is missing.
 *
 * @param path the path of the file.
 * @param text the text to add.
 * @return a success, or [FileError.MalformedText] for text with an unpaired surrogate.
 * @since 2.0.0
 */
public suspend fun LocalFiles.appendText(path: FilePath, text: String): FilesResult<Unit> =
    writeText(path = path, text = text, options = setOf(OpenOption.Append, OpenOption.Create))

/**
 * Replaces the file at [path] with [bytes] at once: readers see the old content or the new one, never a part.
 *
 * The content is written to a new file with an unpredictable name next to the target, created without following a
 * link, flushed, renamed over the target and, when [isDurable] is set, the directory is flushed as well, so that the
 * new content survives a crash once the call returns. A failure removes the staged file and leaves the target as it
 * was.
 *
 * @param path the path of the file.
 * @param bytes the new content.
 * @param permissions the POSIX permissions of the new file, or `null` for the default of the process.
 * @param isDurable whether the content and the rename are flushed to the disk before the call returns.
 * @return a success or the failure.
 * @since 2.0.0
 */
public suspend fun LocalFiles.writeAtomically(
    path: FilePath,
    bytes: ByteArray,
    permissions: Set<PosixPermission>? = null,
    isDurable: Boolean = true,
): FilesResult<Unit> = performed(path) {
    located(path) { parent, name ->
        staged(parent = parent, name = name, bytes = bytes, permissions = permissions, isDurable = isDurable)
    }
}

/**
 * Returns the position of the first byte in which the files at [first] and [second] differ, the counterpart of
 * `Files.mismatch`.
 *
 * @param first the path of one file.
 * @param second the path of the other file.
 * @return the position, the length of the shorter file when it is a prefix of the other, or `-1` when both are equal.
 * @since 2.0.0
 */
public suspend fun LocalFiles.mismatch(first: FilePath, second: FilePath): FilesResult<Long> {
    if (first == second) return FilesResult.Success(-1L)
    return performed(first) {
        located(first) { leftParent, leftName ->
            leftParent.openFile(leftName, OpenRequest.read(isFollowingLinks = true)).then { left ->
                left.using { opened -> mismatchWith(opened, second) }
            }
        }
    }
}

private fun LocalFiles.mismatchWith(left: FileHandle, second: FilePath): Raw<Long> = located(second) { parent, name ->
    parent.openFile(name, OpenRequest.read(isFollowingLinks = true)).then { right ->
        right.using { opened -> Transfers.mismatch(first = left, second = opened) }
    }
}

private fun staged(
    parent: DirectoryHandle,
    name: String,
    bytes: ByteArray,
    permissions: Set<PosixPermission>?,
    isDurable: Boolean,
): Raw<Unit> {
    val staging = StagingNames.next()
    val written = parent.openFile(staging, OpenRequest.createNew(permissions)).then { handle ->
        handle.using { opened ->
            val content = Transfers.written(to = opened, position = 0, source = bytes, isAppending = false)
            content.then { flushed(opened, isDurable) }
        }
    }
    val renamed = written.then {
        parent.rename(name = staging, target = parent, targetName = name, isReplacing = true)
    }
    if (renamed is Raw.Failed && written.errorOrNull() != FileError.AlreadyExists) {
        parent.delete(staging, isDirectory = false)
    }
    return renamed.then { directoryFlushed(parent, isDurable) }
}

private fun flushed(handle: FileHandle, isDurable: Boolean): Raw<Unit> {
    if (!isDurable) return done
    return handle.sync(isMetadata = true)
}

private fun directoryFlushed(parent: DirectoryHandle, isDurable: Boolean): Raw<Unit> {
    if (!isDurable) return done
    return parent.sync().recover(FileError.Unsupported) { done }
}
