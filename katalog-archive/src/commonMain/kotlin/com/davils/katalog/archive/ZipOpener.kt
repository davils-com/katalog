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

package com.davils.katalog.archive

import com.davils.katalog.archive.internal.ArchiveException
import com.davils.katalog.archive.internal.ArchiveProblem
import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.archive.internal.provider.SourceException
import com.davils.katalog.archive.internal.provider.SourceReader
import com.davils.katalog.archive.internal.provider.toFailure
import com.davils.katalog.archive.internal.zip.ZipArchive
import com.davils.katalog.core.provider.ArchiveOpener
import com.davils.katalog.core.provider.ArchiveSource
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult

/**
 * Opens ZIP and JAR archives as read-only [ZipProvider]s, created with [zipOpener] and registered with
 * `fileSystem { opener(zipOpener()) }`.
 *
 * An archive is recognised by its end of central directory record, never by the extension of its file: a file
 * without one is declined with `null`, so that another opener may try it. The archive is read under the archive
 * limits of the file system, which [ArchiveSource.limits] carries, and the [limits] of this opener. Its central
 * directory is checked against every local header, overlapping entries and broken Zip64 records refuse the whole
 * archive with `FileFailure.Corrupt`, and an archive beyond a limit is refused with `FileFailure.LimitExceeded`.
 * Archives inside an archive are opened by the file system, layer by layer, through this opener again.
 *
 * @property limits the limits only a ZIP archive has.
 * @since 1.0.0
 */
public class ZipOpener internal constructor(public val limits: ZipLimits) : ArchiveOpener {
    /**
     * Opens [source] if it is a ZIP archive.
     *
     * @param source the file that may be an archive.
     * @return the provider of the archive, the failure that refused it, or `null` if it is no ZIP archive.
     * @since 1.0.0
     */
    override suspend fun open(source: ArchiveSource): ProviderResult<FileProvider>? {
        val readLimits = ReadLimits.of(limits, source.limits)
        val attributes = source.attributes
        return try {
            val archive = ZipArchive.open(reader = SourceReader(source), size = attributes.size, limits = readLimits)
            ProviderResult.Success(
                ZipProvider(archive = archive, modifiedAt = attributes.modifiedAt, limits = readLimits),
            )
        } catch (exception: ArchiveException) {
            exception.problem.takeUnless { problem -> problem == NO_ARCHIVE }?.let { problem ->
                ProviderResult.Failure(problem.toFailure())
            }
        } catch (exception: SourceException) {
            ProviderResult.Failure(exception.failure)
        }
    }

    override fun equals(other: Any?): Boolean = other is ZipOpener && limits == other.limits

    override fun hashCode(): Int = limits.hashCode()

    override fun toString(): String = "ZipOpener($limits)"

    private companion object {
        private val NO_ARCHIVE: ArchiveProblem = ArchiveProblem.Corrupt(Defect.MissingEndRecord)
    }
}
