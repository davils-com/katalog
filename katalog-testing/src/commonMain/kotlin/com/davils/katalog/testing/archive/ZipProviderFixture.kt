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

package com.davils.katalog.testing.archive

import com.davils.katalog.archive.ZipOpener
import com.davils.katalog.archive.zipOpener
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.testing.ContractViolation
import com.davils.katalog.testing.ProviderFixture
import com.davils.katalog.testing.ProviderSeed

/**
 * A [ProviderFixture] that writes the seed as a ZIP archive with [zipArchive] and opens it with [opener], so that
 * the read-only contract runs against the provider of `katalog-archive`.
 *
 * Directories of the seed become directory entries; files are deflated when [isDeflated] is set and stored
 * otherwise.
 *
 * @property opener the opener of the archive; `zipOpener()` by default.
 * @property isDeflated whether the files are deflated; `true` by default.
 * @since 1.0.0
 */
public class ZipProviderFixture(
    public val opener: ZipOpener = zipOpener(),
    public val isDeflated: Boolean = true,
) : ProviderFixture {
    /**
     * Writes [seed] as an archive and opens it.
     *
     * @param seed the files and directories.
     * @return the provider of the archive.
     * @throws ContractViolation if the opener declines or refuses the archive.
     * @since 1.0.0
     */
    override suspend fun provider(seed: ProviderSeed): FileProvider {
        val archive = zipArchive {
            seed.directories.sorted().forEach { directory -> entry("$directory/") }
            seed.files.entries.sortedBy { (name, _) -> name }.forEach { (name, content) ->
                entry(name) {
                    data = content
                    if (isDeflated) deflated()
                }
            }
        }
        val opened = opener.open(ByteArchiveSource(archive))
        val success = opened as? ProviderResult.Success
            ?: throw ContractViolation("The archive of the seed was not opened")
        return success.value
    }

    override fun toString(): String = "ZipProviderFixture(isDeflated=$isDeflated)"
}
