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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.files.FileException
import com.davils.katalog.local.internal.log.LocalLog
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class LocalLock(
    override val isShared: Boolean,
    private val log: LocalLog,
    private val released: () -> Unit,
    private val closed: (LocalLock) -> Unit,
) : ProviderLock, AutoCloseable {
    private val freed = AtomicBoolean(false)

    override val isHeld: Boolean get() = !freed.load()

    override suspend fun release() {
        if (!freed.compareAndSet(expectedValue = false, newValue = true)) return
        val failure = try {
            released()
            null
        } catch (refused: FileException) {
            refused
        } finally {
            closed(this)
        }
        failure?.let { found -> log.lockReleaseFailed(found.error) }
    }

    override fun close() {
        if (freed.compareAndSet(expectedValue = false, newValue = true)) closed(this)
    }
}
