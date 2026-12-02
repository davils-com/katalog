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

internal sealed interface Parsed<out T, out P> {
    data class Valid<T>(val value: T) : Parsed<T, Nothing>

    data class Invalid<P>(val problem: P) : Parsed<Nothing, P>
}

internal fun <T, P> Parsed<T, P>.valueOrNull(): T? = when (this) {
    is Parsed.Valid -> value
    is Parsed.Invalid -> null
}

internal fun <T, P> Parsed<T, P>.problemOrNull(): P? = when (this) {
    is Parsed.Valid -> null
    is Parsed.Invalid -> problem
}
