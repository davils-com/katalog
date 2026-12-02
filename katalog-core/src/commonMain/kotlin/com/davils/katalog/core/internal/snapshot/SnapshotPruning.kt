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

package com.davils.katalog.core.internal.snapshot

internal class SnapshotPruning(private val table: NodeTable) {
    fun unload(id: Int, budget: Int) {
        val remembered = mutableListOf<Remembered>()
        rememberBelow(id = id, prefix = "", into = remembered, budget = budget)
        table.childrenOf(id).forEach { child -> releaseTree(child) }
        table.clearChildren(id)
        table.setForgotten(id, Forgotten(remembered).takeIf { remembered.isNotEmpty() })
        table.setFlag(id = id, flag = NodeFlags.LOADED, isSet = false)
    }

    fun dropBelow(id: Int) {
        table.childrenOf(id).forEach { child -> releaseTree(child) }
        table.clearChildren(id)
        table.setFlag(id = id, flag = NodeFlags.LOADED, isSet = false)
        val layer = table.layers[id]
        if (layer != NodeTable.NONE) releaseTree(layer)
        table.layers[id] = NodeTable.NONE
    }

    private fun releaseTree(id: Int) {
        table.childrenOf(id).forEach { child -> releaseTree(child) }
        val layer = table.layers[id]
        if (layer != NodeTable.NONE) releaseTree(layer)
        table.release(id)
    }

    private fun rememberBelow(id: Int, prefix: String, into: MutableList<Remembered>, budget: Int) {
        table.childrenOf(id).forEach { child ->
            val key = Forgotten.key(parent = prefix, folded = table.foldedNames[child])
            if (into.size < budget) into += Remembered(key, table.stamps[child], table.attributes[child])
            rememberBelow(id = child, prefix = key, into = into, budget = budget)
        }
    }
}
