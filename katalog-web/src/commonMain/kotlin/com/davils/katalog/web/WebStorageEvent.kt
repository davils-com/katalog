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

package com.davils.katalog.web

/**
 * A change of a [WebStorage] made by another tab or window of the origin, reported by [WebStorage.changes].
 *
 * An event names the key, never the value; read it with [WebStorage.get]. Changes the own tab makes are not reported,
 * as the browser reports them only to the other tabs.
 *
 * @since 1.0.0
 */
public sealed interface WebStorageEvent {
    /**
     * A value was written under [key].
     *
     * @property key the key, without the prefix.
     * @since 1.0.0
     */
    public class Written internal constructor(public val key: String) : WebStorageEvent {
        override fun equals(other: Any?): Boolean = other is Written && key == other.key

        override fun hashCode(): Int = key.hashCode()

        override fun toString(): String = "WebStorageEvent.Written(key=$key)"
    }

    /**
     * The value under [key] was removed.
     *
     * @property key the key, without the prefix.
     * @since 1.0.0
     */
    public class Removed internal constructor(public val key: String) : WebStorageEvent {
        override fun equals(other: Any?): Boolean = other is Removed && key == other.key

        override fun hashCode(): Int = key.hashCode()

        override fun toString(): String = "WebStorageEvent.Removed(key=$key)"
    }

    /**
     * The whole area was cleared by another tab, or more changes arrived than [WebLimits.MAX_PENDING_CHANGES] before
     * the collector took them: whatever the collector knows about the area is stale and has to be read again.
     *
     * @since 1.0.0
     */
    public object Resynchronize : WebStorageEvent {
        override fun toString(): String = "WebStorageEvent.Resynchronize"
    }
}
