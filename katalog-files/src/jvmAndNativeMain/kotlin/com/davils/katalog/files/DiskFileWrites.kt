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

import com.davils.katalog.files.internal.disk.HandleSink
import com.davils.katalog.files.internal.disk.Texts
import com.davils.katalog.files.internal.disk.Updater
import com.davils.katalog.files.internal.disk.Writing
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.lineSeparator
import com.davils.katalog.files.internal.disk.then
import kotlinx.coroutines.delay
import kotlinx.io.Sink
import kotlinx.io.buffered
import kotlin.time.Clock

/**
 * Writes [text] as UTF-8 to the file: `write(text) { createParents(); ownerOnly(); ifExists(Existing.Fail) }`.
 *
 * By default the write is atomic and durable: the text goes to a new file next to the target, which is flushed and
 * renamed over the target, and the directory is flushed. A reader sees the old content or the new one, never part of
 * it, and the new content survives a crash once the call returns. A symbolic link at the path is replaced, never
 * followed. [WriteOptions] declares otherwise.
 *
 * @param text the text.
 * @param options declares parents, permissions, what happens to an existing file and whether to write in place.
 * @throws FileException if the text has an unpaired surrogate, with [FileError.MalformedText], the parent directory
 * is missing, with [FileError.NotFound], the file exists with `ifExists(Existing.Fail)`, with
 * [FileError.AlreadyExists], or the write fails, all with [FileOperation.Write].
 * @since 2.0.0
 */
public suspend fun DiskFile.write(text: String, options: WriteOptions.() -> Unit = {}) {
    val declared = WriteOptions().apply(options)
    spot.run(FileOperation.Write) {
        Texts.encoded(text).then { bytes -> Writing.bytesWritten(spot, declared, bytes) }
    }
}

/**
 * Writes [bytes] to the file, atomically and durably unless [options] say otherwise, as `write(text)` does.
 *
 * @param bytes the content.
 * @param options declares parents, permissions, what happens to an existing file and whether to write in place.
 * @throws FileException if the parent directory is missing, the file exists with `ifExists(Existing.Fail)` or the
 * write fails, with [FileOperation.Write].
 * @since 2.0.0
 */
public suspend fun DiskFile.write(bytes: ByteArray, options: WriteOptions.() -> Unit = {}) {
    val declared = WriteOptions().apply(options)
    spot.run(FileOperation.Write) { Writing.bytesWritten(spot, declared, bytes) }
}

/**
 * Writes the file through a buffered kotlinx-io [Sink] that [content] fills, atomically and durably unless
 * [options] say otherwise: `write { sink -> sink.writeInt(42) }`.
 *
 * The content is staged next to the file and takes its place only once [content] returned; when [content] throws,
 * the staged file is removed and the file stays as it was. [content] runs in [DiskConfiguration.context].
 *
 * @param options declares parents, permissions, what happens to an existing file and whether to write in place.
 * @param content writes to the sink, which must not escape.
 * @throws FileException if the parent directory is missing, the file exists with `ifExists(Existing.Fail)` or a write
 * fails, with [FileOperation.Write]; [content] throws what it throws.
 * @since 2.0.0
 */
public suspend fun DiskFile.write(options: WriteOptions.() -> Unit = {}, content: (Sink) -> Unit) {
    val declared = WriteOptions().apply(options)
    spot.run(FileOperation.Write) {
        Writing.written(spot, declared) { handle ->
            val sink = HandleSink(handle, path).buffered()
            sink.use(content)
            done
        }
    }
}

/**
 * Writes [lines] as UTF-8 text, each followed by the line separator of the disk, `\n` on POSIX and `\r\n` on
 * Windows, atomically and durably unless [options] say otherwise.
 *
 * @param lines the lines.
 * @param options declares parents, permissions, what happens to an existing file and whether to write in place.
 * @throws FileException as `write(text)` does.
 * @since 2.0.0
 */
public suspend fun DiskFile.writeLines(lines: List<String>, options: WriteOptions.() -> Unit = {}) {
    val separator = disk.style.lineSeparator
    write(text = lines.joinToString(separator = "") { line -> line + separator }, options = options)
}

/**
 * Writes [text] only if nothing exists at the path yet, atomically: the check and the write are one call of the
 * operating system that refuses an existing entry, a rename without replacing or, where the file system has none, a
 * hard link, as [MoveOptions] describes, so that two writers never both win.
 *
 * @param text the text.
 * @return whether the text was written; `false` when an entry existed.
 * @throws FileException as `write(text)` does, and with [FileError.Unsupported] where the file system can neither
 * rename without replacing nor link.
 * @since 2.0.0
 */
public suspend fun DiskFile.writeIfAbsent(text: String): Boolean {
    val declared = WriteOptions().apply { ifExists(Existing.Keep) }
    return spot.run(FileOperation.Write) {
        Texts.encoded(text).then { bytes -> Writing.bytesWritten(spot, declared, bytes) }
    }
}

/**
 * Writes [bytes] only if nothing exists at the path yet, atomically, as `writeIfAbsent(text)` does.
 *
 * @param bytes the content.
 * @return whether the content was written; `false` when an entry existed.
 * @throws FileException as `write(bytes)` does.
 * @since 2.0.0
 */
public suspend fun DiskFile.writeIfAbsent(bytes: ByteArray): Boolean {
    val declared = WriteOptions().apply { ifExists(Existing.Keep) }
    return spot.run(FileOperation.Write) { Writing.bytesWritten(spot, declared, bytes) }
}

/**
 * Reads, changes and replaces the UTF-8 text of the file atomically under an exclusive lock:
 * `update { old -> old.replace("a", "b") }`.
 *
 * The lock keeps other `update` and `withLock` calls of any process on the same file out while the text is read and
 * replaced; a writer that takes no lock is not kept out. Because the new text replaces the file with a new one, a
 * `withLock` held on the old file no longer covers the path afterwards; see [withLock]. The wait for the lock is
 * bounded by [LockPolicy.timeout] of the disk. The new text replaces the file atomically and durably, keeping its
 * permissions. [transform] runs in [DiskConfiguration.context] and may run again when the file was replaced while the
 * lock was awaited.
 *
 * @param transform makes the new text of the old one.
 * @return the new text.
 * @throws FileException if the file is missing, with [FileError.NotFound], another holder kept the lock for the
 * timeout, with [FileError.Timeout], the file is longer than [DiskLimits.maxReadSize], or the text is no valid UTF-8,
 * all with [FileOperation.Update], and with [FileError.Unsupported] on the JDK on Windows, which cannot replace a file
 * it holds open; [transform] throws what it throws.
 * @since 2.0.0
 */
public suspend fun DiskFile.update(transform: (String) -> String): String {
    val configuration = disk.configuration
    val deadline = configuration.timeSource.markNow() + configuration.locks.timeout
    val updater = Updater(limit = configuration.limits.readLimit, transform = transform)
    var updated = spot.run(FileOperation.Update) { updater.attempted(spot) }
    while (updated == null && deadline.hasNotPassedNow()) {
        delay(configuration.locks.pollInterval)
        updated = spot.run(FileOperation.Update) { updater.attempted(spot) }
    }
    return updated ?: throw FileException(
        error = FileError.Timeout,
        path = path,
        operation = FileOperation.Update,
        systemCode = null,
    )
}

/**
 * Writes [text] as UTF-8 at the end of the file, creating it when it is missing; a symbolic link at the path is never
 * followed.
 *
 * An append is neither staged nor flushed: concurrent appends of whole calls do not interleave on POSIX, and a crash
 * may lose what was appended last.
 *
 * @param text the text.
 * @throws FileException if the text has an unpaired surrogate, the parent directory is missing, or the write fails,
 * with [FileOperation.Append].
 * @since 2.0.0
 */
public suspend fun DiskFile.append(text: String) {
    spot.run(FileOperation.Append) { Texts.encoded(text).then { bytes -> Writing.appended(spot, bytes) } }
}

/**
 * Writes [bytes] at the end of the file, creating it when it is missing, as `append(text)` does.
 *
 * @param bytes the content.
 * @throws FileException if the parent directory is missing or the write fails, with [FileOperation.Append].
 * @since 2.0.0
 */
public suspend fun DiskFile.append(bytes: ByteArray) {
    spot.run(FileOperation.Append) { Writing.appended(spot, bytes) }
}

/**
 * Writes [line] and the line separator of the disk at the end of the file: `appendLine("event=started")`.
 *
 * @param line the line, without a line break.
 * @throws FileException as `append(text)` does.
 * @since 2.0.0
 */
public suspend fun DiskFile.appendLine(line: String) {
    append(line + disk.style.lineSeparator)
}

/**
 * Creates the file empty when it is missing and sets its times of modification and access to now otherwise, the
 * counterpart of `touch` and of `Files.createFile`.
 *
 * @throws FileException if the parent directory is missing or the change fails, with [FileOperation.Create].
 * @since 2.0.0
 */
public suspend fun DiskFile.touch() {
    val now = Clock.System.now()
    spot.run(FileOperation.Create) { Writing.touched(spot, now) }
}
