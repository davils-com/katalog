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

package com.davils.katalog.core.mount

import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.FileProvider
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * Where the entries of a mount come from.
 *
 * @since 1.0.0
 */
public sealed interface MountSource {
    /**
     * A provider the application created.
     *
     * @property provider the provider, which the file system closes when the mount is detached.
     * @since 1.0.0
     */
    public class Provider internal constructor(public val provider: FileProvider) : MountSource {
        private val facts: List<Any> get() = listOf(provider)

        override fun equals(other: Any?): Boolean = other is Provider && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the source with the simple type name of the provider.
         *
         * @return the source.
         * @since 1.0.0
         */
        override fun toString(): String = "Provider(${provider::class.simpleName.orEmpty()})"
    }

    /**
     * An archive file in another mount, opened by an `ArchiveOpener` of the file system and read-only.
     *
     * @property path the archive file.
     * @since 1.0.0
     */
    public class Archive internal constructor(public val path: Path) : MountSource {
        private val facts: List<Any> get() = listOf(path)

        override fun equals(other: Any?): Boolean = other is Archive && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the source with the path escaped and shortened by `SafeText`.
         *
         * @return the source.
         * @since 1.0.0
         */
        override fun toString(): String = "Archive(${SafeText.quoted(path.toString())})"
    }
}
