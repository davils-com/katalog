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

package com.davils.katalog.core.fixture

import com.davils.kore.testing.HostileFragments
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map

private const val MAX_FRAGMENTS: Int = 24

private val PATH_FRAGMENTS: List<String> = listOf(
    "/", "//", ".", "..", "!", "!/", "\\", "\\\\", "C:", "c:", "a", "b.md", "é", "é", "\u0000", "\uD800",
    "*", "**", "?", "[", "]", "[!", "{", "}", ",", "-", "localhost", ":", "x".repeat(40),
) +
    HostileFragments.all

val adversarialText: Arb<String> =
    Arb.list(Arb.element(PATH_FRAGMENTS), 0..MAX_FRAGMENTS).map { parts -> parts.joinToString("") }
