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
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.ensureExists
import com.davils.katalog.files.write
import com.davils.katalog.local.localProvider
import com.davils.katalog.testing.ProviderFixture
import com.davils.katalog.testing.ProviderSeed

internal class RealDiskFixture : ProviderFixture {
    private var base: DiskDirectory? = null
    private var created: Int = 0

    suspend fun within(block: suspend () -> Unit) {
        scratch { directory ->
            base = directory
            try {
                block()
            } finally {
                base = null
            }
        }
    }

    override suspend fun provider(seed: ProviderSeed): FileProvider {
        created += 1
        val root = checkNotNull(base).directory("provider-$created")
        root.ensureExists()
        seed.directories.forEach { directory -> root.directory(directory).ensureExists() }
        seed.files.forEach { [path, content] -> root.file(path).write(content.toByteArray()) { createParents() } }
        return localProvider { this.root = root.hostPath }
    }

    override fun toString(): String = "RealDiskFixture"
}
