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

package com.davils.katalog.core.event

/**
 * Where the changes of a [FileChangeBatch] come from.
 *
 * @since 1.0.0
 */
public enum class ChangeOrigin {
    /**
     * An operation of the file system itself, such as a write.
     *
     * @since 1.0.0
     */
    Own,

    /**
     * A listing or a refresh that found the changes of someone else, such as after a hint of a watcher.
     *
     * @since 1.0.0
     */
    External,

    /**
     * A full listing after the file system or a subscriber lost track, such as after a watcher restarted.
     *
     * @since 1.0.0
     */
    Resynchronization,
}
