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

import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.core.provider.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class OpfsCommits(private val tree: OpfsTree, private val locks: LockBackend, private val lockName: String?) {
    private val mutex: Mutex = Mutex()

    suspend fun appended(file: OpfsFile, bytes: ByteArray, operation: FileOperation): ProviderResult<Unit> {
        if (bytes.isEmpty()) return ProviderResult.Success(Unit)
        return mutex.withLock {
            val held = lockName?.let { name -> locks.acquire(name = name, mode = LockMode.Exclusive, wait = true) }
            val lock = held?.valueOrNull() ?: UNLOCKED
            try {
                atTheEnd(file, bytes, operation)
            } finally {
                lock.release()
            }
        }
    }

    private suspend fun atTheEnd(file: OpfsFile, bytes: ByteArray, operation: FileOperation): ProviderResult<Unit> {
        val end = OpfsFailures.provided(file.facts(), operation).map { facts -> facts.size }
        return end.flatMap { position ->
            val outcome = OpfsTransfers.write(
                file = file,
                chunks = flowOf(bytes),
                maxBytes = Long.MAX_VALUE,
                keepExistingData = true,
                startPosition = position,
            )
            val failure = outcome.failure?.let { found -> failureOf(found, position + bytes.size, operation) }
            failure?.let { found -> ProviderResult.Failure(found) } ?: ProviderResult.Success(Unit)
        }
    }

    private suspend fun failureOf(failure: BrowserFailure, actual: Long, operation: FileOperation) =
        when (failure == BrowserFailure.QuotaExceeded) {
            true -> OpfsFailures.quotaExceeded(actual = actual, allowed = tree.remainingBytes())
            false -> OpfsFailures.fileFailureOf(failure, operation)
        }

    private companion object {
        val UNLOCKED: HeldLock = HeldLock {}
    }
}
