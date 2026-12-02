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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.path.Path
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val STRIPES: Int = 64

internal class PathStripes {
    private val mutexes: List<Mutex> = List(STRIPES) { Mutex() }

    suspend fun <T> withPath(path: Path, block: suspend () -> T): T = mutexes[indexOf(path)].withLock { block() }

    private fun indexOf(path: Path): Int = path.hashCode().mod(STRIPES)
}
