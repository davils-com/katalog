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

package com.davils.katalog.directories

/**
 * Where the operating system keeps one [StorageArea] of the user, or why it keeps it nowhere.
 *
 * @since 1.0.0
 */
public sealed interface StorageLocation {
    /**
     * The area this location belongs to.
     *
     * @since 1.0.0
     */
    public val area: StorageArea

    /**
     * The path of the location, or `null` if it is [Missing].
     *
     * @since 1.0.0
     */
    public val pathOrNull: HostPath?

    /**
     * A location the operating system names.
     *
     * @property area the area this location belongs to.
     * @property path the absolute path of the directory; it may not exist yet.
     * @since 1.0.0
     */
    public class Resolved internal constructor(
        override val area: StorageArea,
        public val path: HostPath,
    ) : StorageLocation {
        override val pathOrNull: HostPath get() = path

        private val facts: List<Any> get() = listOf(area, path)

        override fun equals(other: Any?): Boolean = other is Resolved && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        override fun toString(): String = "Resolved(area=$area, path=<${path.style} path>)"
    }

    /**
     * A location that has no directory.
     *
     * @property area the area this location belongs to.
     * @property gap why the area has no directory.
     * @since 1.0.0
     */
    public class Missing internal constructor(
        override val area: StorageArea,
        public val gap: StorageGap,
    ) : StorageLocation {
        override val pathOrNull: HostPath? get() = null

        private val facts: List<Any> get() = listOf(area, gap)

        override fun equals(other: Any?): Boolean = other is Missing && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        override fun toString(): String = "Missing(area=$area, gap=$gap)"
    }
}
