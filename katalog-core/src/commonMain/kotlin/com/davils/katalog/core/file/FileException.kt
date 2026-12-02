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

package com.davils.katalog.core.file

import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * Thrown by [getOrThrow] for a failed [FileResult].
 *
 * The message shows the path escaped and shortened by `SafeText` and the [failure], never a message of a provider;
 * the cause is the throwable of a [FileFailure.Failed].
 *
 * @property path the path the operation failed at.
 * @property failure why it failed.
 * @since 1.0.0
 */
public class FileException internal constructor(
    public val path: Path,
    public val failure: FileFailure,
) : RuntimeException(
    "The operation failed at ${SafeText.quoted(path.toString())}: $failure",
    (failure as? FileFailure.Failed)?.cause,
)
