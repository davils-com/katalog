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

package com.davils.katalog.core.internal.append

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.internal.runtime.Changes
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.AppendableProvider
import com.davils.katalog.core.provider.MovableProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.failureOrNull
import com.davils.katalog.core.provider.getOrNull
import com.davils.katalog.core.provider.map

internal class Shifts(private val changes: Changes) {
    private val shifted: MutableList<Shift> = mutableListOf()

    suspend fun shift(
        movable: MovableProvider,
        appendable: AppendableProvider,
        names: List<Path>,
    ): ProviderResult<Unit> {
        var result = tolerated(deleted(appendable, names.last()))
        var index = names.lastIndex - 1
        while (result is ProviderResult.Success && index >= 0) {
            result = tolerated(moved(provider = movable, source = names[index], target = names[index + 1]))
            index -= 1
        }
        return result
    }

    fun record() {
        shifted.forEach { shift ->
            when (shift) {
                is Shift.Deleted -> {
                    changes.deleted(shift.path)
                }

                is Shift.Moved -> {
                    changes.moved(source = shift.source, target = shift.target, attributes = shift.attributes)
                }
            }
        }
    }

    private suspend fun deleted(provider: AppendableProvider, oldest: Path): ProviderResult<Unit> {
        val deleted = provider.delete(oldest.outer)
        if (deleted is ProviderResult.Success) shifted += Shift.Deleted(oldest)
        return deleted
    }

    private suspend fun moved(provider: MovableProvider, source: Path, target: Path): ProviderResult<Unit> {
        val moved = provider.move(source = source.outer, target = target.outer, isOverwriting = true)
        val attributes = moved.getOrNull()
        if (attributes != null) shifted += Shift.Moved(source = source, target = target, attributes = attributes)
        return moved.map { }
    }

    private fun tolerated(result: ProviderResult<Unit>): ProviderResult<Unit> {
        val failure = result.failureOrNull()?.takeUnless { found -> found == FileFailure.NotFound }
        return failure?.let { found -> ProviderResult.Failure(found) } ?: ProviderResult.Success(Unit)
    }

    private sealed interface Shift {
        class Deleted(val path: Path) : Shift

        class Moved(val source: Path, val target: Path, val attributes: FileAttributes) : Shift
    }
}
