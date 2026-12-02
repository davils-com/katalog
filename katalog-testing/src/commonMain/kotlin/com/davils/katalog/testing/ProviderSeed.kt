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

package com.davils.katalog.testing

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableMap
import com.davils.kore.core.collection.immutableSet
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

/**
 * The files and directories a provider under test starts with.
 *
 * @param files the files by their relative paths, such as `docs/readme.md`; the directories above them are implied.
 * @param directories the relative paths of directories, empty ones included.
 * @since 1.0.0
 */
public class ProviderSeed(files: Map<String, ByteString> = emptyMap(), directories: Set<String> = emptySet()) {
    /**
     * The files by their relative paths.
     *
     * @since 1.0.0
     */
    public val files: Map<String, ByteString> = files.immutableMap()

    /**
     * The relative paths of directories.
     *
     * @since 1.0.0
     */
    public val directories: Set<String> = directories.immutableSet()

    private val facts: List<Any> get() = listOf(files, directories)

    override fun equals(other: Any?): Boolean = other is ProviderSeed && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the number of files and directories of the seed.
     *
     * @return the seed.
     * @since 1.0.0
     */
    override fun toString(): String = "ProviderSeed(files=${files.size}, directories=${directories.size})"

    /**
     * Holds the seed the contract uses.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The seed every check of a [ProviderContract] starts with: `a.md` holding `hello`, `one/a.md` holding `a`,
         * `one/two/b.md` holding `b`, the empty directory `empty` and a staged write `.katalog-staging.<token>.part`
         * that every listing must hide.
         *
         * @since 1.0.0
         */
        public val STANDARD: ProviderSeed = ProviderSeed(
            files = mapOf(
                "a.md" to "hello".encodeToByteString(),
                "one/a.md" to "a".encodeToByteString(),
                "one/two/b.md" to "b".encodeToByteString(),
                ".katalog-staging.0123456789abcdef.part" to "x".encodeToByteString(),
            ),
            directories = setOf("empty"),
        )
    }
}
