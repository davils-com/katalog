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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.Rollback
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.budget.WorkBudget

internal class Report(private val operation: FileOperation, limits: FileLimits) {
    private val entries: WorkBudget = WorkBudget(limits.maxOperationEntries.toLong(), FileLimit.OperationEntries.name)
    private val failures: MutableList<FileResult.Failure> = mutableListOf()

    val bytes: ByteBudget = ByteBudget(limits.maxOperationBytes, FileLimit.OperationBytes)

    var completed: Int = 0
        private set

    private var omitted: Int = 0

    val isClean: Boolean get() = failures.isEmpty() && omitted == 0

    fun refusal(path: Path): FileResult.Failure? {
        val isAlreadyExhausted = entries.isExhausted
        if (entries.tryCharge()) return null
        val exceeded = FileResult.Failure(
            path,
            FileFailure.LimitExceeded(
                limit = FileLimit.OperationEntries,
                actual = entries.maximum + 1,
                allowed = entries.maximum,
            ),
        )
        if (!isAlreadyExhausted) failed(exceeded)
        return exceeded
    }

    fun completed() {
        completed++
    }

    fun failed(failure: FileResult.Failure) {
        val isKept = failures.size < FileSystemLimits.MAX_REPORTED_FAILURES
        if (isKept) failures += failure
        if (!isKept) omitted++
    }

    fun failed(path: Path, failure: FileFailure) {
        failed(FileResult.Failure(path, failure))
    }

    fun incomplete(rollback: Rollback): FileFailure.Incomplete = FileFailure.Incomplete(
        operation = operation,
        completed = completed,
        failures = failures,
        omitted = omitted,
        rollback = rollback,
    )
}
