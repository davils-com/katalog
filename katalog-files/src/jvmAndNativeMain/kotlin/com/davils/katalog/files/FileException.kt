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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.Remedies
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * The failure of an operation of a [Disk]: what went wrong, where, during what and what to do about it.
 *
 * Every operation of a [Disk] and its handles throws it, except for a cancellation of the calling coroutine and an
 * argument a caller got wrong, such as a range outside an array. The message names the operation, the error and the
 * path, which it shows escaped and shortened through `SafeText` of Kore, and for [FileError.Failed] the [systemCode],
 * followed by the [remedy]; it never shows content. Code that prefers results wraps the call in [attempt].
 *
 * @property error why the operation failed; a `when` over it is exhaustive.
 * @property path the path the failure belongs to, or `null` when it belongs to no single path.
 * @property operation what the disk was doing.
 * @property systemCode the error code of the operating system, such as `errno` or the result of `GetLastError`, or
 * `null` when none is known.
 * @since 2.0.0
 */
public class FileException internal constructor(
    public val error: FileError,
    public val path: FilePath?,
    public val operation: FileOperation,
    public val systemCode: Int?,
) : Exception(messageOf(error = error, path = path, operation = operation, systemCode = systemCode)) {
    /**
     * What a caller can do about the failure: one constant English sentence for each error and operation.
     *
     * Reading a missing file, for example, suggests
     * `Create the file first, or read it with readTextOrNull(), readBytesOrNull() or readTextOr { }.`
     *
     * @since 2.0.0
     */
    public val remedy: String get() = Remedies.of(error = error, operation = operation)
}

private fun messageOf(error: FileError, path: FilePath?, operation: FileOperation, systemCode: Int?): String {
    val shownPath = path?.let { found -> " of ${SafeText.quoted(found.toString())}" }.orEmpty()
    val failedCode = systemCode?.takeIf { error == FileError.Failed }
    val shownCode = failedCode?.let { code -> " (system code $code)" }.orEmpty()
    return "$operation$shownPath failed with $error$shownCode. ${Remedies.of(error = error, operation = operation)}"
}
