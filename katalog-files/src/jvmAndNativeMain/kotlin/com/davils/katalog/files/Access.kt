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

package com.davils.katalog.files

/**
 * What the running program may do with an entry, as the operating system decides with its permissions and access
 * lists, returned by `access()` of a handle; the counterpart of `Files.isReadable`, `isWritable` and `isExecutable`.
 *
 * @property isReadable whether the file may be read or the directory listed.
 * @property isWritable whether the file may be written or the entries of the directory changed.
 * @property isExecutable whether the file may be run or the directory entered.
 * @since 2.0.0
 */
public class Access internal constructor(
    public val isReadable: Boolean,
    public val isWritable: Boolean,
    public val isExecutable: Boolean,
) {
    override fun equals(other: Any?): Boolean = other is Access &&
        isReadable == other.isReadable &&
        isWritable == other.isWritable &&
        isExecutable == other.isExecutable

    override fun hashCode(): Int = listOf(isReadable, isWritable, isExecutable).hashCode()

    override fun toString(): String =
        "Access(isReadable=$isReadable, isWritable=$isWritable, isExecutable=$isExecutable)"
}
