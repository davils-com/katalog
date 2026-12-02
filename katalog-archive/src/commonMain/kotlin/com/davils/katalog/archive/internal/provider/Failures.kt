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

package com.davils.katalog.archive.internal.provider

import com.davils.katalog.archive.internal.ArchiveException
import com.davils.katalog.archive.internal.ArchiveLimit
import com.davils.katalog.archive.internal.ArchiveProblem
import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit

private val LIMITS: Map<ArchiveLimit, FileLimit> = mapOf(
    ArchiveLimit.Entries to FileLimit.ArchiveEntries,
    ArchiveLimit.CentralDirectorySize to FileLimit.ArchiveEntries,
    ArchiveLimit.TotalDeclaredSize to FileLimit.ArchiveUncompressedBytes,
    ArchiveLimit.CompressionRatio to FileLimit.ArchiveCompressionRatio,
    ArchiveLimit.EntrySize to FileLimit.FileSize,
    ArchiveLimit.TotalInflatedSize to FileLimit.ArchiveUncompressedBytes,
    ArchiveLimit.InMemorySize to FileLimit.FileSize,
)

internal fun ArchiveProblem.toFailure(): FileFailure = when (this) {
    is ArchiveProblem.Corrupt -> FileFailure.Corrupt(reasonOf(defect))
    is ArchiveProblem.LimitExceeded -> FileFailure.LimitExceeded(LIMITS.getValue(limit), actual, allowed)
    is ArchiveProblem.Unsupported -> FileFailure.Unsupported(FileOperation.Read)
}

internal fun failureOf(cause: Throwable): FileFailure? {
    val problem = (cause as? ArchiveException)?.problem
    return problem?.toFailure() ?: (cause as? SourceException)?.failure
}

private fun reasonOf(defect: Defect): String {
    val words = StringBuilder("the ZIP archive is corrupt: ")
    defect.name.forEachIndexed { index, character ->
        if (index > 0 && character.isUpperCase()) words.append(' ')
        words.append(character.lowercaseChar())
    }
    return words.toString()
}
