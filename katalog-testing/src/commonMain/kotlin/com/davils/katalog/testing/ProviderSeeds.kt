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

package com.davils.katalog.testing

import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WritableProvider
import kotlinx.coroutines.flow.flowOf

private const val UNLIMITED: Long = Long.MAX_VALUE

/**
 * Writes the directories and the files of [seed] through the writing capability of this provider.
 *
 * @param seed what to write.
 * @throws ContractViolation if the provider refuses to write the seed.
 * @since 1.0.0
 */
public suspend fun WritableProvider.seed(seed: ProviderSeed) {
    seed.directories.forEach { directory ->
        val created = createDirectory(RelativePath.parse(directory))
        if (created is ProviderResult.Failure) throw ContractViolation("The seed directory was refused: $created")
    }
    seed.files.forEach { (path, content) ->
        val written = write(
            path = RelativePath.parse(path),
            chunks = flowOf(content),
            mode = WriteMode.Replace,
            maxSize = UNLIMITED,
        )
        if (written is ProviderResult.Failure) throw ContractViolation("The seed file was refused: $written")
    }
}
