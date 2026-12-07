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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.internal.log.LogNotes
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.ReservedNames
import com.davils.kore.core.principal.currentPrincipal

internal const val CLOSED: String = "the file system was closed"

internal class Gate(
    private val table: MountTable,
    private val telemetry: FileSystemTelemetry,
    private val isClosed: () -> Boolean,
) {
    suspend fun refusal(path: Path, operation: FileOperation?): FileFailure? {
        val mount = table[path.scheme]
        val closed = FileFailure.Unavailable(CLOSED).takeIf { isClosed() }
        if (closed != null || mount == null) return closed ?: FileFailure.NotMounted
        return limitOf(path, mount) ?: operation?.let { checked -> accessOf(path, checked, mount) }
    }

    fun notesOf(scheme: Scheme): LogNotes? = table[scheme]?.notes

    private fun limitOf(path: Path, mount: AttachedMount): FileFailure? {
        val length = path.toString().length.toLong()
        val limits = mount.limits
        return exceeded(limit = FileLimit.PathLength, actual = length, allowed = limits.maxPathLength.toLong())
            ?: exceeded(limit = FileLimit.Depth, actual = path.depth.toLong(), allowed = limits.maxDepth.toLong())
            ?: exceeded(
                limit = FileLimit.ArchiveNesting,
                actual = path.archiveNesting.toLong(),
                allowed = limits.archive.maxNesting.toLong(),
            )
    }

    private suspend fun accessOf(path: Path, operation: FileOperation, mount: AttachedMount): FileFailure? {
        val principal = currentPrincipal()
        val isReadOnly = mount.configuration.isReadOnly || path.isArchiveEntry
        val refusal = AccessRefusal.ReadOnlyMount.takeIf { operation.isMutating && isReadOnly }
            ?: AccessRefusal.ReservedName.takeIf { path.segments.any { name -> ReservedNames.isReserved(name) } }
            ?: mount.configuration.access.refusal(
                path = path,
                operation = operation,
                principal = principal,
                sensitivity = mount.sensitivity,
            )
            ?: return null
        telemetry.denied(scheme = path.scheme, operation = operation, refusal = refusal, principal = principal?.id)
        return FileFailure.AccessDenied(operation, refusal)
    }

    private fun exceeded(limit: FileLimit, actual: Long, allowed: Long): FileFailure? =
        FileFailure.LimitExceeded(limit, actual, allowed).takeIf { actual > allowed }
}
