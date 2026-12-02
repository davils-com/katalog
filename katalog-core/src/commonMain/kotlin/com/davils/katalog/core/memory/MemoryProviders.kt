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

package com.davils.katalog.core.memory

import com.davils.katalog.core.mount.MountBuilder

/**
 * Creates a provider that keeps its entries in memory.
 *
 * @param block declares the clock, the owner and the bounds of the provider.
 * @return the provider, empty but for its root.
 * @throws com.davils.kore.core.validation.report.ValidationException if a declaration breaks a rule.
 * @since 1.0.0
 */
public fun memoryProvider(block: MemoryProviderBuilder.() -> Unit = {}): MemoryProvider {
    val builder = MemoryProviderBuilder()
    builder.block()
    return MemoryProvider(builder.build())
}

/**
 * Backs the mount with [provider], a provider in memory.
 *
 * @param provider the provider; a new empty one by default.
 * @since 1.0.0
 */
public fun MountBuilder.memory(provider: MemoryProvider = memoryProvider()) {
    this.provider = provider
}
