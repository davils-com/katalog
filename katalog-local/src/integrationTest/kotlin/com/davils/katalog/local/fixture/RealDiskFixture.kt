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

package com.davils.katalog.local.fixture

import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.directories.toHostPath
import com.davils.katalog.local.localProvider
import com.davils.katalog.testing.ProviderFixture
import com.davils.katalog.testing.ProviderSeed
import kotlinx.coroutines.Dispatchers
import java.nio.file.Files
import java.nio.file.Path
import kotlin.coroutines.CoroutineContext

internal class RealDiskFixture(private val dispatcher: CoroutineContext = Dispatchers.IO) : ProviderFixture {
    override suspend fun provider(seed: ProviderSeed): FileProvider {
        val directory = seeded(seed)
        return localProvider {
            root = directory.toHostPath()
            context = dispatcher
        }
    }

    private fun seeded(seed: ProviderSeed): Path {
        val directory = Files.createTempDirectory("katalog-contract").toRealPath()
        seed.directories.forEach { relative -> Files.createDirectories(directory.resolve(relative)) }
        seed.files.forEach { (relative, content) ->
            val file = directory.resolve(relative)
            Files.createDirectories(file.parent)
            Files.write(file, content.toByteArray())
        }
        return directory
    }

    override fun toString(): String = "RealDiskFixture"
}
