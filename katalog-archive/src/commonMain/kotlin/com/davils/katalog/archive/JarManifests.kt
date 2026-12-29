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

import com.davils.katalog.core.FileSystem
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.readBytes
import com.davils.kore.core.failure.isolated

private const val MAX_UTF8_BYTES_PER_UNIT: Long = 3L
private const val OVER_LIMITS: String = "the manifest exceeds its limits"

/**
 * Reads the JAR manifest of [archive], `META-INF/MANIFEST.MF` inside it, through the openers of this file system.
 *
 * The manifest is read only up to three bytes for every UTF-16 code unit [ZipLimits.maxManifestLength] allows and
 * decoded as UTF-8, malformed sequences replaced; then [JarManifest.parse] applies the limits, so a manifest within
 * that byte budget whose decoded text is longer than [ZipLimits.maxManifestLength] is corrupt.
 *
 * @param archive the archive, such as `app://lib/tool.jar`.
 * @param limits the limits of the manifest; [ZipLimits.DEFAULT] by default.
 * @return the manifest, `null` if the archive has none, the failure of a missing or unreadable archive,
 * `FileFailure.LimitExceeded` with `FileLimit.FileSize` for a
 * manifest of more bytes than the budget, `FileFailure.Corrupt` for one whose text is longer than
 * [ZipLimits.maxManifestLength] or beyond the limits of its sections or attributes, or the failure of the read.
 * @throws IllegalArgumentException if [archive] is the root of a mount.
 * @since 1.0.0
 */
public suspend fun FileSystem.manifest(archive: Path, limits: ZipLimits = ZipLimits.DEFAULT): FileResult<JarManifest?> {
    val present = stat(archive)
    if (present is FileResult.Failure) return present
    val path = archive.archiveRoot().resolve(JarManifest.PATH)
    val allowed = limits.maxManifestLength * MAX_UTF8_BYTES_PER_UNIT
    return when (val read = readBytes(path = path, length = allowed + 1L)) {
        is FileResult.Success -> {
            parsed(
                path = path,
                bytes = read.value.toByteArray(),
                allowed = allowed,
                limits = limits,
            )
        }

        is FileResult.Failure -> {
            FileResult.Success(null).takeIf { read.failure == FileFailure.NotFound } ?: read
        }
    }
}

private fun parsed(path: Path, bytes: ByteArray, allowed: Long, limits: ZipLimits): FileResult<JarManifest?> {
    val tooLong = FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = bytes.size.toLong(), allowed = allowed)
    if (bytes.size > allowed) return FileResult.Failure(path = path, failure = tooLong)
    val manifest = isolated { JarManifest.parse(bytes.decodeToString(), limits) }.getOrNull()
    return manifest?.let { found -> FileResult.Success(found) }
        ?: FileResult.Failure(path = path, failure = FileFailure.Corrupt(OVER_LIMITS))
}
