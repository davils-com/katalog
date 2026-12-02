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

import kotlin.jvm.JvmInline

private const val HALF: Int = 32
private const val LOW_MASK: Long = 0xFFFFFFFFL

@JvmInline
internal value class NodeRef(private val packed: Long) {
    val id: Int get() = (packed ushr HALF).toInt()

    val generation: Int get() = (packed and LOW_MASK).toInt()

    companion object {
        val NONE: NodeRef = NodeRef(0L)

        fun of(id: Int, generation: Int): NodeRef = NodeRef(id.toLong() shl HALF or (generation.toLong() and LOW_MASK))
    }
}
