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

/**
 * Opens an archive file, such as a ZIP, as a read-only [FileProvider] of its entries.
 *
 * A file system asks its openers in the order they were declared when a path lies in an archive, such as
 * `data://bundle.zip!/readme.md`, or when an archive is mounted. It opens each archive once, while other callers wait
 * for that opening, keeps a bounded number open and closes one only when no stream reads from it any more. The
 * opener runs inside `attempted` of Kore; what it throws is reported as [FileFailure.Failed].
 *
 * @since 1.0.0
 */
public fun interface ArchiveOpener {
    /**
     * Opens [source] if this opener reads its format.
     *
     * @param source the archive file, read through ranged reads.
     * @return the provider of the entries, a failure such as [FileFailure.Corrupt] or
     * [FileFailure.LimitExceeded] for an archive of its format that cannot be opened, or `null` if the file is not
     * of its format, so that the next opener is asked.
     * @since 1.0.0
     */
    public suspend fun open(source: ArchiveSource): ProviderResult<FileProvider>?
}
