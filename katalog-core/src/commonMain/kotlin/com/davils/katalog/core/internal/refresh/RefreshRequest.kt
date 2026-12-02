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

package com.davils.katalog.core.internal.refresh

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.path.Path
import kotlinx.coroutines.CompletableDeferred

internal class RefreshRequest(
    val path: Path,
    val isRecursive: Boolean,
    val maxDepth: Int,
    val origin: ChangeOrigin,
    private val completions: List<CompletableDeferred<FileChangeBatch>> = listOf(CompletableDeferred()),
) {
    val completion: CompletableDeferred<FileChangeBatch> get() = completions.first()

    fun covers(other: RefreshRequest): Boolean {
        val isBelow = other.path.startsWith(path) && other.path.layers.size == path.layers.size
        val depth = other.path.depth - path.depth
        val isShallowSame = depth == 0 && !other.isRecursive
        val isWithinDepth = isRecursive && depth + other.maxDepth <= maxDepth
        return isBelow && (isShallowSame || isWithinDepth)
    }

    fun absorb(other: RefreshRequest): RefreshRequest = RefreshRequest(
        path = path,
        isRecursive = isRecursive || other.isRecursive,
        maxDepth = maxOf(a = maxDepth, b = other.maxDepth),
        origin = maxOf(a = origin, b = other.origin),
        completions = completions + other.completions,
    )

    fun complete(batch: FileChangeBatch) {
        completions.forEach { completion -> completion.complete(batch) }
    }

    fun cancel() {
        completions.forEach { completion -> completion.cancel() }
    }
}
