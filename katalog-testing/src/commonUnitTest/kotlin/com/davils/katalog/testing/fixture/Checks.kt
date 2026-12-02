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

package com.davils.katalog.testing.fixture

import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.testing.ProviderCheck
import com.davils.katalog.testing.ProviderFixture
import com.davils.katalog.testing.seed

fun List<ProviderCheck>.named(name: String): ProviderCheck = single { check -> check.name == name }

fun List<ProviderCheck>.inGroup(group: String): List<ProviderCheck> = filter { check -> check.group == group }

fun seeded(wrap: (MemoryProvider) -> FileProvider): ProviderFixture = ProviderFixture { seed ->
    val memory = memoryProvider()
    memory.seed(seed)
    wrap(memory)
}
