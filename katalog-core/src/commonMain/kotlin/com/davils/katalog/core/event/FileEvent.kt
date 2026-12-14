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

package com.davils.katalog.core.event

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * One change the snapshot of a file system saw.
 *
 * Events are derived from the difference between what the snapshot held and what a provider reported, never from a
 * hint alone. Every event has a [sequence] number from one counter per file system, so events order across batches.
 *
 * @since 1.0.0
 */
public sealed interface FileEvent {
    /**
     * The number of the event, rising across every event of the file system.
     *
     * @since 1.0.0
     */
    public val sequence: Long

    /**
     * The path the event concerns.
     *
     * @since 1.0.0
     */
    public val path: Path

    /**
     * An entry appeared.
     *
     * @property sequence see [FileEvent.sequence].
     * @property path see [FileEvent.path].
     * @property attributes the attributes of the new entry.
     * @since 1.0.0
     */
    public class Created internal constructor(
        override val sequence: Long,
        override val path: Path,
        public val attributes: FileAttributes,
    ) : FileEvent {
        /**
         * Returns the event with the path escaped.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "Created($sequence, ${SafeText.quoted(path.toString())})"
    }

    /**
     * An entry disappeared.
     *
     * @since 1.0.0
     */
    public class Deleted internal constructor(override val sequence: Long, override val path: Path) : FileEvent {
        /**
         * Returns the event with the path escaped.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "Deleted($sequence, ${SafeText.quoted(path.toString())})"
    }

    /**
     * The content of an entry changed: its size, its time of change or its kind.
     *
     * @property sequence see [FileEvent.sequence].
     * @property path see [FileEvent.path].
     * @property previous the stamp the entry had.
     * @property current the stamp the entry has now.
     * @since 1.0.0
     */
    public class ContentChanged internal constructor(
        override val sequence: Long,
        override val path: Path,
        public val previous: ModificationStamp,
        public val current: ModificationStamp,
    ) : FileEvent {
        /**
         * Returns the event with the path escaped.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String =
            "ContentChanged($sequence, ${SafeText.quoted(path.toString())}, $previous -> $current)"
    }

    /**
     * Only the attributes of an entry changed, such as its permissions.
     *
     * @property sequence see [FileEvent.sequence].
     * @property path see [FileEvent.path].
     * @property attributes the new attributes.
     * @since 1.0.0
     */
    public class AttributesChanged internal constructor(
        override val sequence: Long,
        override val path: Path,
        public val attributes: FileAttributes,
    ) : FileEvent {
        /**
         * Returns the event with the path escaped.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String = "AttributesChanged($sequence, ${SafeText.quoted(path.toString())})"
    }

    /**
     * An entry moved from [path] to [target] within the file system.
     *
     * @property sequence see [FileEvent.sequence].
     * @property path see [FileEvent.path].
     * @property target where the entry is now.
     * @since 1.0.0
     */
    public class Moved internal constructor(
        override val sequence: Long,
        override val path: Path,
        public val target: Path,
    ) : FileEvent {
        /**
         * Returns the event with both paths escaped.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String =
            "Moved($sequence, ${SafeText.quoted(path.toString())} -> ${SafeText.quoted(target.toString())})"
    }

    /**
     * The file system lost track of what happened below [path], because listing it again failed, or a subscriber
     * fell behind and missed events: what it knows below [path] may be stale and is to be read again.
     *
     * A [com.davils.katalog.core.provider.ProviderHint.Resync] of a provider does not cause this event by itself: the
     * file system lists the path again and emits the differences it finds as other events, and only a listing that
     * fails ends in this event.
     *
     * @property sequence see [FileEvent.sequence].
     * @property path see [FileEvent.path].
     * @property isRecursive whether everything below [path] is concerned, or only [path] itself.
     * @since 1.0.0
     */
    public class Resynchronized internal constructor(
        override val sequence: Long,
        override val path: Path,
        public val isRecursive: Boolean,
    ) : FileEvent {
        /**
         * Returns the event with the path escaped.
         *
         * @return the event.
         * @since 1.0.0
         */
        override fun toString(): String =
            "Resynchronized($sequence, ${SafeText.quoted(path.toString())}, isRecursive=$isRecursive)"
    }
}
