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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A [FilesResult.Failure] thrown by [getOrThrow].
 *
 * The message names the error and shows the path escaped and shortened.
 *
 * @property error why the operation failed.
 * @property path the path the failure belongs to, or `null`.
 * @property systemCode the error code of the operating system, or `null`.
 * @since 2.0.0
 */
public class FilesException(
    public val error: FileError,
    public val path: FilePath?,
    public val systemCode: Int?,
) : Exception(messageOf(error, path))

private fun messageOf(error: FileError, path: FilePath?): String {
    val shownPath = path?.let { found -> " at ${SafeText.quoted(found.toString())}" }.orEmpty()
    return "The operation failed with $error$shownPath"
}
