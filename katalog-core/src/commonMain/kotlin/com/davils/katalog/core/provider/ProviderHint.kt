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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.core.provider

import com.davils.katalog.core.path.RelativePath
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A hint of a [WatchableProvider] that something below its root changed.
 *
 * A hint only says where to look: the file system folds the hints of a short window into refreshes, lists what they
 * name and derives the change events from the difference, so a lost or a wrong hint never corrupts the snapshot.
 *
 * @since 1.0.0
 */
public sealed interface ProviderHint {
    /**
     * The entry at [path] or its direct entries changed.
     *
     * @property path the entry, or the directory whose entries changed.
     * @since 1.0.0
     */
    public class Touched(public val path: RelativePath) : ProviderHint {
        private val facts: List<Any> get() = listOf(path)

        override fun equals(other: Any?): Boolean = other is Touched && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the hint with the path escaped and shortened by `SafeText`.
         *
         * @return the hint.
         * @since 1.0.0
         */
        override fun toString(): String = "Touched(${SafeText.quoted(path.toString())})"
    }

    /**
     * The provider lost track of what happened below [path], such as after an overflow of its queue, and the file
     * system must list it again.
     *
     * The file system refreshes [path], recursively or not, and emits the differences it finds as change events of
     * the origin [com.davils.katalog.core.event.ChangeOrigin.Resynchronization] for a recursive refresh or
     * [com.davils.katalog.core.event.ChangeOrigin.External] for one that is not. It emits a
     * [com.davils.katalog.core.event.FileEvent.Resynchronized] only when that listing fails.
     *
     * @property path the root of what to list again.
     * @property isRecursive whether everything below [path] is to be listed again, or only [path] itself.
     * @since 1.0.0
     */
    public class Resync(public val path: RelativePath, public val isRecursive: Boolean) : ProviderHint {
        private val facts: List<Any> get() = listOf(path, isRecursive)

        override fun equals(other: Any?): Boolean = other is Resync && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the hint with the path escaped and shortened by `SafeText`.
         *
         * @return the hint.
         * @since 1.0.0
         */
        override fun toString(): String = "Resync(${SafeText.quoted(path.toString())}, isRecursive=$isRecursive)"
    }

    /**
     * The entry at [from] moved to [to].
     *
     * @property from where the entry was.
     * @property to where the entry is now.
     * @since 1.0.0
     */
    public class Moved(public val from: RelativePath, public val to: RelativePath) : ProviderHint {
        private val facts: List<Any> get() = listOf(from, to)

        override fun equals(other: Any?): Boolean = other is Moved && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the hint with both paths escaped and shortened by `SafeText`.
         *
         * @return the hint.
         * @since 1.0.0
         */
        override fun toString(): String =
            "Moved(${SafeText.quoted(from.toString())}, ${SafeText.quoted(to.toString())})"
    }
}
