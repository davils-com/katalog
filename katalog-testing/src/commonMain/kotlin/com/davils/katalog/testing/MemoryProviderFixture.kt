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

import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.provider.FileProvider

/**
 * The fixture of a fresh [MemoryProvider] per check, seeded through its writing capability; it runs the contract
 * against the provider in memory of the core.
 *
 * @since 1.0.0
 */
public object MemoryProviderFixture : ProviderFixture {
    /**
     * Returns a new provider in memory that holds [seed].
     *
     * @param seed what the provider holds.
     * @return the provider.
     * @since 1.0.0
     */
    override suspend fun provider(seed: ProviderSeed): FileProvider {
        val provider = memoryProvider()
        provider.seed(seed)
        return provider
    }

    /**
     * Returns the name of the fixture.
     *
     * @return the fixture.
     * @since 1.0.0
     */
    override fun toString(): String = "MemoryProviderFixture"
}
