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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.katalog.core.internal.snapshot

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

private const val KEEP_NUMERATOR: Int = 9
private const val KEEP_DENOMINATOR: Int = 10
private const val SCAN_ROUNDS: Int = 2

internal class Snapshot(val maxNodes: Int, sequence: SequenceCounter) {
    private val lock: Guard = guard()
    private val table: NodeTable = NodeTable()
    private val pruning: SnapshotPruning = SnapshotPruning(table)
    private val writer: SnapshotWriter = SnapshotWriter(table, pruning, sequence)
    private val versions: AtomicLong = AtomicLong(0L)
    private var hand: Int = 1

    val version: Long get() = versions.load()

    val nodeCount: Int get() = lock.locked { table.count }

    fun <T> locked(block: SnapshotWriter.() -> T): T = lock.locked {
        val result = writer.block()
        if (writer.isChanged) settle()
        result
    }

    private fun settle() {
        writer.isChanged = false
        versions.incrementAndFetch()
        if (table.count > maxNodes) evict(maxNodes / KEEP_DENOMINATOR * KEEP_NUMERATOR)
    }

    private fun evict(target: Int) {
        var scanned = 0
        val budget = table.capacity * SCAN_ROUNDS
        while (table.count > target && scanned < budget) {
            val id = hand
            hand = (hand + 1).takeIf { next -> next in table.ids } ?: 1
            scanned++
            visit(id)
        }
        writer.isChanged = false
    }

    private fun visit(id: Int) {
        val isCandidate = table.isPresent(id) &&
            table.hasFlag(id = id, flag = NodeFlags.LOADED) &&
            !table.hasFlag(id = id, flag = NodeFlags.MOUNT_ROOT)
        if (!isCandidate) return
        val isReferenced = table.hasFlag(id = id, flag = NodeFlags.REFERENCED)
        if (isReferenced) return table.setFlag(id = id, flag = NodeFlags.REFERENCED, isSet = false)
        pruning.unload(id, budget = maxOf(a = 0, b = maxNodes - table.forgottenCount))
    }
}
