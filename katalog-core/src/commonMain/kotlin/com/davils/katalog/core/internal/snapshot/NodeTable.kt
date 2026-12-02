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

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.path.CaseSensitivity
import kotlin.time.Instant

private const val INITIAL_CAPACITY: Int = 256
private const val FIRST_ID: Int = 1

internal class NodeTable {
    private var generations: IntArray = IntArray(INITIAL_CAPACITY)
    private var flags: IntArray = IntArray(INITIAL_CAPACITY)
    private var children: Array<IntArray?> = arrayOfNulls(INITIAL_CAPACITY)
    private var forgotten: Array<Forgotten?> = arrayOfNulls(INITIAL_CAPACITY)
    private var next: Int = FIRST_ID
    private val free: ArrayDeque<Int> = ArrayDeque()

    var capacity: Int = INITIAL_CAPACITY
        private set

    var parents: IntArray = IntArray(INITIAL_CAPACITY)
        private set

    var stamps: LongArray = LongArray(INITIAL_CAPACITY)
        private set

    var layers: IntArray = IntArray(INITIAL_CAPACITY)
        private set

    var names: Array<String> = Array(INITIAL_CAPACITY) { "" }
        private set

    var foldedNames: Array<String> = Array(INITIAL_CAPACITY) { "" }
        private set

    var foldings: Array<CaseSensitivity> = Array(INITIAL_CAPACITY) { CaseSensitivity.Sensitive }
        private set

    var attributes: Array<FileAttributes> = Array(INITIAL_CAPACITY) { VACANT }
        private set

    var count: Int = 0
        private set

    var forgottenCount: Int = 0
        private set

    val ids: IntRange get() = FIRST_ID until next

    fun allocate(parent: Int, name: String, folding: CaseSensitivity, attributes: FileAttributes, stamp: Long): Int {
        val id = free.removeFirstOrNull() ?: grownId()
        parents[id] = parent
        flags[id] = NodeFlags.REFERENCED
        stamps[id] = stamp
        layers[id] = NONE
        names[id] = name
        foldedNames[id] = foldings[parent].fold(name)
        foldings[id] = folding
        this.attributes[id] = attributes
        count++
        return id
    }

    fun release(id: Int) {
        setForgotten(id, value = null)
        parents[id] = NONE
        generations[id]++
        flags[id] = 0
        layers[id] = NONE
        names[id] = ""
        foldedNames[id] = ""
        foldings[id] = CaseSensitivity.Sensitive
        attributes[id] = VACANT
        children[id] = null
        count--
        free.addLast(id)
    }

    fun ref(id: Int): NodeRef = NodeRef.of(id, generations[id])

    fun resolve(ref: NodeRef): Int {
        val id = ref.id
        val isLive = id in ids && generations[id] == ref.generation
        return id.takeIf { isLive } ?: NONE
    }

    fun isPresent(id: Int): Boolean = id != NONE && attributes[id] !== VACANT

    fun hasFlag(id: Int, flag: Int): Boolean = NodeFlags.has(flags[id], flag)

    fun setFlag(id: Int, flag: Int, isSet: Boolean) {
        val cleared = flags[id] and flag.inv()
        flags[id] = (flags[id] or flag).takeIf { isSet } ?: cleared
    }

    fun childrenOf(id: Int): IntArray = children[id] ?: EMPTY

    fun childNamed(parent: Int, name: String): Int {
        if (parent == NONE) return NONE
        return child(parent, foldedBelow(parent, name))
    }

    fun foldedBelow(parent: Int, name: String): String = foldings[parent].fold(name)

    fun touched(id: Int): Int {
        if (id != NONE) setFlag(id, NodeFlags.REFERENCED, isSet = true)
        return id
    }

    fun child(parent: Int, folded: String): Int {
        val siblings = children[parent] ?: return NONE
        return siblings.getOrNull(binarySearch(siblings, folded)) ?: NONE
    }

    fun setChildren(parent: Int, ids: IntArray) {
        children[parent] = ids.sortedBy { id -> foldedNames[id] }.toIntArray()
    }

    fun addChild(parent: Int, id: Int) {
        val siblings = childrenOf(parent)
        val insertion = -binarySearch(siblings, foldedNames[id]) - 1
        val before = siblings.copyOfRange(fromIndex = 0, toIndex = insertion)
        val after = siblings.copyOfRange(fromIndex = insertion, toIndex = siblings.size)
        children[parent] = before + id + after
    }

    fun removeChild(parent: Int, id: Int) {
        val siblings = children[parent] ?: return
        children[parent] = siblings.filter { sibling -> sibling != id }.toIntArray()
    }

    fun clearChildren(id: Int) {
        children[id] = null
    }

    fun rename(id: Int, parent: Int, name: String) {
        parents[id] = parent
        names[id] = name
        foldedNames[id] = foldings[parent].fold(name)
    }

    fun forgottenOf(id: Int): Forgotten? = forgotten[id]

    fun setForgotten(id: Int, value: Forgotten?) {
        forgottenCount -= forgotten[id]?.size ?: 0
        forgotten[id] = value
        forgottenCount += value?.size ?: 0
    }

    private fun binarySearch(siblings: IntArray, folded: String): Int {
        var low = 0
        var high = siblings.lastIndex
        var found = -1
        while (low <= high && found < 0) {
            val middle = low + high ushr 1
            val order = foldedNames[siblings[middle]].compareTo(folded)
            if (order == 0) found = middle
            if (order < 0) low = middle + 1
            if (order > 0) high = middle - 1
        }
        return found.takeIf { found >= 0 } ?: -(low + 1)
    }

    private fun grownId(): Int {
        if (next == capacity) grow()
        return next++
    }

    private fun grow() {
        val added = capacity
        capacity += added
        parents = parents.copyOf(capacity)
        generations = generations.copyOf(capacity)
        flags = flags.copyOf(capacity)
        stamps = stamps.copyOf(capacity)
        layers = layers.copyOf(capacity)
        names += Array(added) { "" }
        foldedNames += Array(added) { "" }
        foldings += Array(added) { CaseSensitivity.Sensitive }
        attributes += Array(added) { VACANT }
        children = children.copyOf(capacity)
        forgotten = forgotten.copyOf(capacity)
    }

    companion object {
        const val NONE: Int = 0
        val VACANT: FileAttributes = FileAttributes(
            FileKind.Other,
            size = 0L,
            modifiedAt = Instant.fromEpochMilliseconds(0L),
        )
        private val EMPTY: IntArray = IntArray(0)
    }
}
