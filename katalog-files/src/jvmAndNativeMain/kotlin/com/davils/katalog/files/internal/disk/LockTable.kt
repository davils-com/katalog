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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FilesLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard

internal object LockTable {
    private val lock = guard()
    private val held: MutableMap<FileKey, MutableList<LockRange>> = HashMap()
    private var count: Int = 0

    fun reserve(key: FileKey?, range: LockRange): Raw<Unit> {
        if (key == null) return done
        return lock.locked { reserved(key, range) }
    }

    fun free(key: FileKey, range: LockRange) {
        lock.locked {
            val ranges = held[key]
            val isRemoved = ranges?.remove(range) == true
            if (isRemoved) count--
            if (ranges?.isEmpty() == true) held.remove(key)
        }
    }

    private fun reserved(key: FileKey, range: LockRange): Raw<Unit> {
        val ranges = held.getOrPut(key) { ArrayList() }
        val isConflicting = ranges.any { other -> conflicting(first = other, second = range) }
        val isFull = count >= FilesLimits.MAX_LOCKS
        val failure = FileError.Locked.takeIf { isConflicting } ?: FileError.LimitExceeded.takeIf { isFull }
        if (failure != null) {
            if (ranges.isEmpty()) held.remove(key)
            return failure.failed()
        }
        ranges.add(range)
        count++
        return done
    }

    private fun conflicting(first: LockRange, second: LockRange): Boolean {
        val isOverlapping = first.position < endOf(second) && second.position < endOf(first)
        val isExclusive = !first.isShared || !second.isShared
        return isOverlapping && isExclusive
    }

    private fun endOf(range: LockRange): Long =
        range.position + minOf(a = range.size, b = Long.MAX_VALUE - range.position)
}
