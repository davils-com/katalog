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

import com.davils.katalog.core.provider.FileProvider

/**
 * Creates the provider under test for a [ProviderContract], filled with a seed.
 *
 * Every check asks for a fresh provider and closes it when it is done, so a fixture of a disk creates a fresh
 * directory per call and a fixture of an archive builds a fresh archive.
 *
 * @since 1.0.0
 */
public fun interface ProviderFixture {
    /**
     * Returns a new provider that holds exactly the files and directories of [seed].
     *
     * @param seed what the provider holds.
     * @return the provider.
     * @since 1.0.0
     */
    public suspend fun provider(seed: ProviderSeed): FileProvider
}
