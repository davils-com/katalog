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

package com.davils.katalog.core.mount

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.access.FileAccess
import com.davils.katalog.core.ignore.IgnoreRules
import com.davils.katalog.core.internal.inDuration
import com.davils.katalog.core.internal.inSetting
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.FileProvider
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.time.Duration

/**
 * The declaration of a [MountBuilder], validated before the mount is attached.
 *
 * @param builder the builder.
 * @since 1.0.0
 */
public class MountConfiguration internal constructor(builder: MountBuilder) : Validatable {
    private val declaredProvider: FileProvider? = builder.provider
    private val declaredArchive: Path? = builder.archivePath

    /**
     * See [MountBuilder.scheme].
     *
     * @since 1.0.0
     */
    public val scheme: Scheme = builder.scheme

    /**
     * See [MountBuilder.caseSensitivity].
     *
     * @since 1.0.0
     */
    public val caseSensitivity: CaseSensitivity = builder.caseSensitivity

    /**
     * See [MountBuilder.concurrency].
     *
     * @since 1.0.0
     */
    public val concurrency: Int = builder.concurrency

    /**
     * See [MountBuilder.timeout].
     *
     * @since 1.0.0
     */
    public val timeout: Duration = builder.timeout

    /**
     * See [MountBuilder.access].
     *
     * @since 1.0.0
     */
    public val access: FileAccess = builder.access

    /**
     * See [MountBuilder.limits]; when set, they replace the limits of the file system completely.
     *
     * @since 1.0.0
     */
    public val limits: FileLimits? = builder.limits

    /**
     * See [MountBuilder.ignore].
     *
     * @since 1.0.0
     */
    public val ignore: IgnoreRules = builder.ignore

    /**
     * Where the entries come from: the provider, or the archive if no provider was declared; `null` only for a
     * declaration that the validation refuses.
     *
     * @since 1.0.0
     */
    public val source: MountSource?
        get() = declaredProvider?.let { provider -> MountSource.Provider(provider) }
            ?: declaredArchive?.let { path -> MountSource.Archive(path) }

    /**
     * Whether the mount was declared read-only; always `true` for an archive. See [MountBuilder.isReadOnly].
     *
     * @since 1.0.0
     */
    public val isReadOnly: Boolean = builder.isReadOnly || declaredArchive != null

    /**
     * Whether a provider that can watch is watched; always `false` for an archive.
     *
     * @since 1.0.0
     */
    public val isWatched: Boolean = builder.isWatched && declaredArchive == null

    override fun ValidationScope.validate() {
        validateSource()
        inSetting(property = ::concurrency, value = concurrency, ceiling = FileSystemLimits.HARD_CONCURRENCY)
        inDuration(::timeout, timeout)
        if (!access.isValidUnder(caseSensitivity)) {
            fail(
                ::access,
                "holds a pattern that is no glob under $caseSensitivity",
                FileSystemViolationCodes.INVALID_GLOB,
            )
        }
        val isIgnoreValid = ignore.patterns.all { pattern -> Glob.problemOf(pattern, caseSensitivity) == null }
        if (!isIgnoreValid) {
            fail(
                ::ignore,
                "holds a pattern that is no glob under $caseSensitivity",
                FileSystemViolationCodes.INVALID_GLOB,
            )
        }
    }

    override fun toString(): String = "MountConfiguration($scheme, isReadOnly=$isReadOnly, isWatched=$isWatched)"

    private fun ValidationScope.validateSource() {
        if (declaredProvider == null && declaredArchive == null) {
            fail(::source, "is neither a provider nor an archive", FileSystemViolationCodes.MISSING_SOURCE)
        }
        if (declaredProvider != null && declaredArchive != null) {
            fail(::source, "is both a provider and an archive", FileSystemViolationCodes.AMBIGUOUS_SOURCE)
        }
        val archive = declaredArchive ?: return
        val isInvalid = archive.scheme == scheme || archive.isRoot || archive.innermost.isEmpty
        if (isInvalid) {
            fail(
                ::source,
                "names an archive in the mount itself or a root",
                FileSystemViolationCodes.INVALID_ARCHIVE,
            )
        }
    }
}
