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

import com.davils.katalog.core.append.Appender
import com.davils.katalog.core.append.AppenderBuilder
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.file.map
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.path.Path
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration

/**
 * Opens the file at [path] for appending only new bytes, as a log needs, creating it and the directories above it
 * if it is missing; checked as [FileOperation.Write].
 *
 * Unlike [FileSystem.write] with [WriteMode.Append], which copies the old content to stay atomic, an append costs only
 * its own bytes. A mount whose provider cannot append answers [FileFailure.Unsupported]; there is no fallback to
 * copying. With a rotation, every rotated name is checked as [FileOperation.Move] and the last one as
 * [FileOperation.Delete] as well, and the provider must move entries. Closing the file system or detaching the
 * mount closes the appender.
 *
 * @param path the file.
 * @param block declares the appender: when it flushes and how it rotates.
 * @return the appender, or the failure.
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration breaks a rule.
 * @since 1.1.0
 */
public suspend fun FileSystem.appender(path: Path, block: AppenderBuilder.() -> Unit = {}): FileResult<Appender> {
    val builder = AppenderBuilder()
    builder.block()
    val declared = builder.build()
    return appends.open(path, declared).map { session -> Appender(session) }
}

/**
 * Reads the file at [path] line by line as UTF-8; checked as [FileOperation.Read].
 *
 * A line ends with a line feed, a carriage return before it is dropped, and the text after the last line feed is
 * the last line. The flow stops with [FileFailure.Corrupt] at a line that is no valid UTF-8 and with
 * [FileFailure.LimitExceeded] at a line of more than [FileLimits.maxLineLength] bytes; a failure is always the
 * last element. The file is read in chunks as [FileSystem.read] does, so its size is bounded by [FileLimits.maxFileSize].
 *
 * @param path the file.
 * @return the lines.
 * @since 1.1.0
 */
public fun FileSystem.lines(path: Path): Flow<FileResult<String>> = lineReads.lines(path)

/**
 * Reads the file at [path] line by line as [lines] does, then waits for lines appended to it, as `tail -f` does;
 * checked as [FileOperation.Read] every [interval].
 *
 * Only whole lines are emitted. A file that is missing is waited for. A file that became smaller or was created
 * again, as after a rotation, is read again from its start; before that, the rest of the old file is read from
 * its first rotated name, such as `inventory.1.log`, as far as the provider can tell that it is the same file.
 * The flow runs until it is cancelled or a failure other than [FileFailure.NotFound] ends it as its last element.
 *
 * @param path the file.
 * @param isFromEnd whether only lines appended from now on are emitted; `false` by default.
 * @param interval how long to wait between two looks at the file; [FileSystem.DEFAULT_FOLLOW_INTERVAL] by default.
 * @return the lines.
 * @throws IllegalArgumentException if [interval] is not positive.
 * @since 1.1.0
 */
public fun FileSystem.follow(
    path: Path,
    isFromEnd: Boolean = false,
    interval: Duration = FileSystem.DEFAULT_FOLLOW_INTERVAL,
): Flow<FileResult<String>> {
    require(interval.isPositive()) { "The interval of a follow must be positive" }
    return lineReads.follow(path, isFromEnd, interval)
}
