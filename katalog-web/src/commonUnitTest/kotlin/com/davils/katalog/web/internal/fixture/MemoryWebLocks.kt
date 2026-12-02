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

package com.davils.katalog.web.internal.fixture

import com.davils.katalog.web.internal.BrowserFailure
import com.davils.katalog.web.internal.BrowserResult
import com.davils.katalog.web.internal.HeldLock
import com.davils.katalog.web.internal.LockBackend
import com.davils.katalog.web.internal.LockMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

internal class MemoryWebLocks : LockBackend {
    private val holdings: MutableStateFlow<Map<String, Holding>> = MutableStateFlow(emptyMap())

    override suspend fun acquire(name: String, mode: LockMode, wait: Boolean): BrowserResult<HeldLock> {
        val isExclusive = mode == LockMode.Exclusive
        var isTaken = taken(name, isExclusive)
        while (wait && !isTaken) {
            holdings.first { current -> isFree(current[name], isExclusive) }
            isTaken = taken(name, isExclusive)
        }
        return when (isTaken) {
            true -> BrowserResult.Ok(HeldLock { given(name) })
            false -> BrowserResult.Failed(BrowserFailure.Busy)
        }
    }

    private fun taken(name: String, isExclusive: Boolean): Boolean {
        var isTaken = false
        holdings.update { current ->
            val holding = current[name]
            isTaken = isFree(holding, isExclusive)
            val next = Holding(isExclusive = isExclusive, count = (holding?.count ?: 0) + 1)
            current.takeUnless { isTaken } ?: current.plus(name to next)
        }
        return isTaken
    }

    private fun given(name: String) {
        holdings.update { current ->
            val holding = current.getValue(name)
            val next = holding.copy(count = holding.count - 1)
            (current - name).takeIf { next.count == 0 } ?: current.plus(name to next)
        }
    }

    private fun isFree(holding: Holding?, isExclusive: Boolean): Boolean =
        holding == null || !(isExclusive || holding.isExclusive)

    private data class Holding(val isExclusive: Boolean, val count: Int)
}
