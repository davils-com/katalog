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

package com.davils.katalog.core.fixture

import com.davils.katalog.core.FileEntry
import com.davils.katalog.core.FileSystem
import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.failureOrNull
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.path.Path
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList

val FileResult<*>.problem: FileFailure? get() = failureOrNull()?.failure

val FileResult<*>.incomplete: FileFailure.Incomplete get() = problem.shouldBeInstanceOf<FileFailure.Incomplete>()

val FileResult<FileChangeBatch>.onlyEvent: FileEvent
    get() {
        val batch = getOrThrow()
        return batch.events.single()
    }

suspend fun <T> Flow<FileResult<T>>.values(): List<T> = toList().map { result -> result.getOrThrow() }

suspend fun <T> Flow<FileResult<T>>.onlyProblem(): FileFailure? {
    val only = toList().single()
    return only.problem
}

suspend fun FileSystem.namesIn(path: Path): List<String> {
    val listed = list(path).getOrThrow()
    return listed.mapNotNull { entry -> entry.name }
}

suspend fun FileSystem.parentOf(path: Path): FileEntry? {
    val entry = entry(path).getOrThrow()
    return entry.parent
}

suspend fun <T> Flow<FileResult<T>>.problems(): List<FileFailure> = toList().mapNotNull { result -> result.problem }
