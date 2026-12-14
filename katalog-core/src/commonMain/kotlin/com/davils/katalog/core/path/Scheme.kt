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

import com.davils.katalog.core.internal.grammar.SchemeGrammar
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.jvm.JvmInline

/**
 * The name of a mount, the part of a [Path] before `://`, such as `file`, `memory` or `config`.
 *
 * A scheme is a lower-case ASCII letter followed by at most [FileSystemLimits.MAX_SCHEME_LENGTH] `- 1` lower-case
 * ASCII letters, digits, `+`, `-` and `.`. [of] lowers only the ASCII letters `A` to `Z`; every other character, such
 * as the Kelvin sign that `lowercase()` would turn into `k`, is refused, so two schemes that look alike are the same
 * scheme or no scheme at all. A scheme is immutable and exists on the JVM, on Wasm and on Kotlin/Native.
 *
 * @property value the scheme in its canonical lower-case form.
 * @since 1.0.0
 */
@JvmInline
public value class Scheme private constructor(public val value: String) : Comparable<Scheme> {
    /**
     * Compares the schemes by their text.
     *
     * @param other the scheme to compare with.
     * @return the order of the two texts.
     * @since 1.0.0
     */
    override fun compareTo(other: Scheme): Int = value.compareTo(other.value)

    /**
     * Returns the scheme as it is written, such as `memory`.
     *
     * @return the scheme.
     * @since 1.0.0
     */
    override fun toString(): String = value

    /**
     * Creates and checks schemes.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The scheme `file`, under which the paths of the operating system are written; see [Path.file].
         *
         * @since 1.0.0
         */
        public val FILE: Scheme = Scheme("file")

        /**
         * Returns the scheme written as [text], with the ASCII letters lowered.
         *
         * @param text the scheme, such as `Memory`.
         * @return the scheme.
         * @throws IllegalArgumentException if [text] is no scheme; the message shows it escaped and shortened.
         * @since 1.0.0
         */
        @OptIn(DavilsInternal::class)
        public fun of(text: String): Scheme = ofOrNull(text)
            ?: throw IllegalArgumentException("${SafeText.quoted(text)} is no scheme")

        /**
         * Returns the scheme written as [text], with the ASCII letters lowered, or `null` if it is none.
         *
         * @param text the scheme, such as `Memory`.
         * @return the scheme, or `null`.
         * @since 1.0.0
         */
        public fun ofOrNull(text: String): Scheme? {
            if (text.length > FileSystemLimits.MAX_SCHEME_LENGTH) return null
            val lowered = SchemeGrammar.lowered(text)
            return Scheme(lowered).takeIf { SchemeGrammar.isValid(lowered) }
        }

        /**
         * Tells whether [text] is a scheme in its canonical lower-case form.
         *
         * @param text the text to check.
         * @return `true` if [text] is a canonical scheme.
         * @since 1.0.0
         */
        public fun isValid(text: String): Boolean = SchemeGrammar.isValid(text)
    }
}
