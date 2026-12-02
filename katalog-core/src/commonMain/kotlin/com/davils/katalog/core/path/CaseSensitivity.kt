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

package com.davils.katalog.core.path

import com.davils.katalog.core.internal.grammar.composed

/**
 * How a mount compares names: whether two names that differ in letter case or in their Unicode form name the same
 * entry.
 *
 * The [Glob]s of access and ignore rules match under the sensitivity of their mount, so a rule that denies
 * everything below `secret` on a mount that ignores case also denies `SECRET/key`. Letters are lowered by the rules
 * of Unicode without a locale, so the result is the same on every host.
 *
 * @since 1.0.0
 */
public enum class CaseSensitivity {
    /**
     * Names are compared exactly, as on Linux.
     *
     * @since 1.0.0
     */
    Sensitive,

    /**
     * Names that differ only in letter case are the same, as on Windows.
     *
     * @since 1.0.0
     */
    Insensitive,

    /**
     * Names that differ only in letter case or in their Unicode normalisation form, such as a precomposed `é` and an
     * `e` followed by a combining accent, are the same, as on macOS; names are compared in NFC.
     *
     * @since 1.0.0
     */
    InsensitiveNormalized,
    ;

    /**
     * Returns the form of [name] under which this sensitivity compares it.
     *
     * @param name the name to fold.
     * @return [name] itself for [Sensitive], lowered for [Insensitive], composed to NFC and lowered for
     * [InsensitiveNormalized].
     * @since 1.0.0
     */
    public fun fold(name: String): String = when (this) {
        Sensitive -> name
        Insensitive -> name.lowercase()
        InsensitiveNormalized -> composed(name).lowercase()
    }

    /**
     * Tells whether [first] and [second] name the same entry under this sensitivity.
     *
     * @param first the first name.
     * @param second the second name.
     * @return `true` if both fold to the same text.
     * @since 1.0.0
     */
    public fun isSame(first: String, second: String): Boolean = fold(first) == fold(second)
}
