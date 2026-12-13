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

import com.davils.katalog.core.provider.ProviderHint
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal suspend fun Flow<ProviderHint>.awaiting(
    predicate: (ProviderHint) -> Boolean,
    action: suspend () -> Unit,
): ProviderHint = withTimeout(30.seconds) {
    coroutineScope {
        val found = async(start = CoroutineStart.UNDISPATCHED) { first(predicate) }
        delay(100.milliseconds)
        action()
        while (!found.isCompleted) {
            delay(200.milliseconds)
            action()
        }
        found.await()
    }
}
