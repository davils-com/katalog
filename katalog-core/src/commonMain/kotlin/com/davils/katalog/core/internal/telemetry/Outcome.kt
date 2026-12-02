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

package com.davils.katalog.core.internal.telemetry

import com.davils.katalog.core.file.FileFailure
import kotlin.reflect.KClass

private const val WORD_SEPARATOR: Char = '_'

internal object Outcome {
    const val OK: String = "ok"

    private val faults: Set<KClass<out FileFailure>> = setOf(
        FileFailure.TimedOut::class,
        FileFailure.Failed::class,
        FileFailure.Unavailable::class,
        FileFailure.Corrupt::class,
        FileFailure.Overloaded::class,
    )

    fun of(failure: FileFailure?): String {
        if (failure == null) return OK
        return label(failure.toString().substringBefore('('))
    }

    fun isFault(failure: FileFailure?): Boolean = failure != null && failure::class in faults

    fun label(name: String): String = buildString(name.length + 2) {
        name.forEachIndexed { index, character ->
            if (character.isUpperCase() && index > 0) append(WORD_SEPARATOR)
            append(character.lowercaseChar())
        }
    }
}
