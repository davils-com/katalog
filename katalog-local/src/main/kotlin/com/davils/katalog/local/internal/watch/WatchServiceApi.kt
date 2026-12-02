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

package com.davils.katalog.local.internal.watch

import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.Releasable

internal interface WatchServiceApi : Releasable {
    fun register(names: List<String>): HostResult<Long>

    fun cancel(token: Long)

    fun subdirectories(names: List<String>, limit: Int): HostResult<List<String>>

    fun isDirectory(names: List<String>): Boolean

    fun poll(timeoutMillis: Long): HostResult<WatchSignal?>

    override fun close()
}
