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

internal class FakeLocks : LockBackend {
    val requests: MutableList<String> = mutableListOf()
    var failure: BrowserFailure? = null
    var releases: Int = 0

    override suspend fun acquire(name: String, mode: LockMode, wait: Boolean): BrowserResult<HeldLock> {
        requests += "$name/$mode/$wait"
        return failure?.let { refused -> BrowserResult.Failed(refused) }
            ?: BrowserResult.Ok(HeldLock { releases += 1 })
    }
}
