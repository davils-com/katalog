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

package com.davils.katalog.files

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainOnly
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private const val CALLERS: Int = 32
private const val CALLS: Int = 64
private const val PRESSURE_BYTES: Int = 64 * 1_024
private const val MISSING: String = "missing"
private const val DEEPER: String = "deeper"

class FailureCodesTest : FunSpec({
    onEveryBackend { disk ->
        context("the error of a failed call") {
            test("stays the error of the operating system while many callers allocate at once") {
                disk.scratch { directory ->
                    val missing = directory.directory(MISSING)
                    val nested = missing.directory(DEEPER)
                    val file = missing.file(MISSING)

                    val errors = concurrently { failedCalls(missing, nested, file) }

                    errors shouldContainOnly listOf(FileError.NotFound)
                }
            }
        }
    }
})

private suspend fun concurrently(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    block: suspend () -> List<FileError?>,
): List<FileError?> = coroutineScope {
    val callers = List(CALLERS) { async(dispatcher) { block() } }
    callers.awaitAll().flatten()
}

private suspend fun failedCalls(missing: DiskDirectory, nested: DiskDirectory, file: DiskFile): List<FileError?> =
    List(CALLS) { call ->
        val pressure = ByteArray(PRESSURE_BYTES) { index -> (index + call).toByte() }
        check(pressure.size == PRESSURE_BYTES)
        listOf(
            errorOf { missing.realPath() },
            errorOf { nested.realPath() },
            errorOf { missing.list() },
            errorOf { file.readText() },
        )
    }.flatten()

private inline fun errorOf(block: () -> Any): FileError? {
    val failure = attempt(block) as? FileResult.Failure ?: return null
    return failure.exception.error
}
