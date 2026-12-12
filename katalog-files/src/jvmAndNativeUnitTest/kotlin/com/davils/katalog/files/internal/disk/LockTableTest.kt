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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FilesLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val WIDTH: Long = 10
private const val FAR: Long = 100
private val RANGE: LockRange = LockRange(position = 0, size = WIDTH, isShared = false)
private val FAR_RANGE: LockRange = LockRange(position = FAR, size = WIDTH, isShared = false)
private val FARTHER_RANGE: LockRange = LockRange(position = FAR * 2, size = WIDTH, isShared = false)

class LockTableTest : FunSpec({
    context("reserving ranges") {
        test("lets a file without a key pass") {
            LockTable.reserve(key = null, range = RANGE).errorOrNull() shouldBe null
        }

        test("keeps ranges that do not overlap apart") {
            val key = FileKey("lock-table-apart")
            val outcomes = listOf(FAR_RANGE, RANGE, FARTHER_RANGE).map { range -> LockTable.reserve(key, range) }
            listOf(FAR_RANGE, RANGE, FARTHER_RANGE).forEach { range -> LockTable.free(key, range) }

            outcomes.map { outcome -> outcome.errorOrNull() } shouldBe listOf(null, null, null)
        }

        test("refuses an overlapping exclusive range and keeps the held one") {
            val key = FileKey("lock-table-overlap")
            LockTable.reserve(key, RANGE).errorOrNull() shouldBe null

            LockTable.reserve(key, RANGE).errorOrNull() shouldBe FileError.Locked
            LockTable.free(key, RANGE)
            LockTable.reserve(key, RANGE).errorOrNull() shouldBe null
            LockTable.free(key, RANGE)
        }

        test("refuses a range beyond the most locks of the process") {
            val keys = (0..FilesLimits.MAX_LOCKS).map { index -> FileKey("lock-table-full-$index") }
            val outcomes = keys.map { key -> LockTable.reserve(key, RANGE) }
            keys.forEach { key -> LockTable.free(key, RANGE) }

            outcomes.last().errorOrNull() shouldBe FileError.LimitExceeded
            LockTable.reserve(FileKey("lock-table-full-0"), RANGE).errorOrNull() shouldBe null
            LockTable.free(FileKey("lock-table-full-0"), RANGE)
        }
    }

    context("freeing ranges") {
        test("ignores a key it does not hold") {
            val key = FileKey("lock-table-unknown")
            LockTable.free(key, RANGE)

            LockTable.reserve(key, RANGE).errorOrNull() shouldBe null
            LockTable.free(key, RANGE)
        }

        test("keeps the other ranges of a key") {
            val key = FileKey("lock-table-rest")
            LockTable.reserve(key, RANGE)
            LockTable.reserve(key, FAR_RANGE)
            LockTable.free(key, RANGE)
            LockTable.free(key, RANGE)

            LockTable.reserve(key, FAR_RANGE).errorOrNull() shouldBe FileError.Locked
            LockTable.free(key, FAR_RANGE)
        }
    }
})
