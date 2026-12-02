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

package com.davils.katalog.core.internal.grammar

internal sealed interface CharPredicate {
    fun accepts(codePoint: Int): Boolean

    class Exact(private val codePoint: Int) : CharPredicate {
        override fun accepts(codePoint: Int): Boolean = codePoint == this.codePoint
    }

    object AnyCharacter : CharPredicate {
        override fun accepts(codePoint: Int): Boolean = true
    }

    class Ranges(private val bounds: IntArray, private val isNegated: Boolean) : CharPredicate {
        override fun accepts(codePoint: Int): Boolean {
            var index = 0
            var isInside = false
            while (index < bounds.size && !isInside) {
                isInside = codePoint in bounds[index]..bounds[index + 1]
                index += 2
            }
            return isInside != isNegated
        }
    }
}
