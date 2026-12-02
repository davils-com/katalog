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

package com.davils.katalog.core.file

import kotlin.jvm.JvmInline

/**
 * The version of an entry in the snapshot of a file system: it changes whenever the content of the entry is seen to
 * change, and only then.
 *
 * A stamp is handed back to a conditional write, which fails with [FileFailure.Conflict] if the entry changed since.
 * Stamps are drawn from one counter per file system and only compare within it.
 *
 * @property value the number of the stamp.
 * @since 1.0.0
 */
@JvmInline
public value class ModificationStamp(public val value: Long) : Comparable<ModificationStamp> {
    /**
     * Compares the stamps by their number.
     *
     * @param other the stamp to compare with.
     * @return the order of the two numbers.
     * @since 1.0.0
     */
    override fun compareTo(other: ModificationStamp): Int = value.compareTo(other.value)

    /**
     * Returns the number of the stamp.
     *
     * @return the number.
     * @since 1.0.0
     */
    override fun toString(): String = value.toString()
}
