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

package com.davils.katalog.web.internal

internal object UnavailableBrowser : StorageBackend, OpfsBackend, LockBackend, BroadcastBackend, ObserverBackend {
    override fun isAvailable(): Boolean = false

    override fun length(): Int = -1

    override fun keyAt(index: Int, maxLength: Int): String? = null

    override fun read(key: String, maxLength: Int): StorageRead = StorageRead.Failed(BrowserFailure.Unavailable)

    override fun write(key: String, value: String): BrowserFailure = BrowserFailure.Unavailable

    override fun remove(key: String): BrowserFailure = BrowserFailure.Unavailable

    override fun subscribe(maxKeyLength: Int, listener: (StorageNotice) -> Unit): AutoCloseable? = null

    override suspend fun root(): BrowserResult<OpfsDirectory> = BrowserResult.UNAVAILABLE

    override suspend fun estimate(): BrowserResult<StorageEstimate> = BrowserResult.UNAVAILABLE

    override suspend fun persist(): BrowserResult<Boolean> = BrowserResult.UNAVAILABLE

    override suspend fun isPersisted(): BrowserResult<Boolean> = BrowserResult.UNAVAILABLE

    override suspend fun acquire(name: String, mode: LockMode, wait: Boolean): BrowserResult<HeldLock> =
        BrowserResult.UNAVAILABLE

    override fun open(name: String): BrowserResult<BroadcastPort> = BrowserResult.UNAVAILABLE

    override fun observe(
        directory: OpfsDirectory,
        maxPathLength: Int,
        listener: (ObservedChange) -> Unit,
    ): AutoCloseable? = null
}
