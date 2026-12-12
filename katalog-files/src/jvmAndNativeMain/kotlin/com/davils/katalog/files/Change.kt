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

package com.davils.katalog.files

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A change that `changes()` of a [DiskDirectory] or a [DiskFile] observed.
 *
 * A watch observes names, not files: where the backend cannot pair the two names of a rename, a moved entry is
 * reported as [Deleted] at its old path and [Created] at its new one; the backends that poll and the native watch of
 * Windows on the JVM report [Moved].
 *
 * @since 2.0.0
 */
public sealed interface Change {
    /**
     * The path the change belongs to: the new path of a moved entry, the watched directory of an overflow.
     *
     * @since 2.0.0
     */
    public val path: FilePath

    /**
     * An entry appeared, created or moved in.
     *
     * @property path the path of the entry.
     * @since 2.0.0
     */
    public class Created internal constructor(override val path: FilePath) : Change {
        override fun equals(other: Any?): Boolean = other is Created && path == other.path

        override fun hashCode(): Int = path.hashCode()

        override fun toString(): String = "Created(${SafeText.quoted(path.toString())})"
    }

    /**
     * The content or the attributes of an entry changed.
     *
     * @property path the path of the entry.
     * @since 2.0.0
     */
    public class Modified internal constructor(override val path: FilePath) : Change {
        override fun equals(other: Any?): Boolean = other is Modified && path == other.path

        override fun hashCode(): Int = path.hashCode()

        override fun toString(): String = "Modified(${SafeText.quoted(path.toString())})"
    }

    /**
     * An entry disappeared, deleted or moved out.
     *
     * @property path the path of the entry.
     * @since 2.0.0
     */
    public class Deleted internal constructor(override val path: FilePath) : Change {
        override fun equals(other: Any?): Boolean = other is Deleted && path == other.path

        override fun hashCode(): Int = path.hashCode()

        override fun toString(): String = "Deleted(${SafeText.quoted(path.toString())})"
    }

    /**
     * An entry was renamed within the watched tree.
     *
     * @property from the old path of the entry.
     * @property path the new path of the entry.
     * @since 2.0.0
     */
    public class Moved internal constructor(public val from: FilePath, override val path: FilePath) : Change {
        override fun equals(other: Any?): Boolean = other is Moved && from == other.from && path == other.path

        override fun hashCode(): Int = 31 * from.hashCode() + path.hashCode()

        override fun toString(): String =
            "Moved(${SafeText.quoted(from.toString())}, ${SafeText.quoted(path.toString())})"
    }

    /**
     * Changes were lost, because the queue of the operating system or of the watch was full; everything below [path]
     * must be read again.
     *
     * @property path the directory whose changes were lost.
     * @since 2.0.0
     */
    public class Overflow internal constructor(override val path: FilePath) : Change {
        override fun equals(other: Any?): Boolean = other is Overflow && path == other.path

        override fun hashCode(): Int = path.hashCode()

        override fun toString(): String = "Overflow(${SafeText.quoted(path.toString())})"
    }
}
