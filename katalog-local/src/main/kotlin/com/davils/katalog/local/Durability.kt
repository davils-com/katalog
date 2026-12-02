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

package com.davils.katalog.local

/**
 * How durable a completed write of a whole file on the local disk is.
 *
 * Every write of a whole file is atomic either way: the content is staged in a new file next to its target, which is
 * created for the owner only, written, flushed to the disk and then renamed over the target, so a reader sees the old
 * or the new content and never a part of it. The durability decides only whether the rename itself is flushed.
 *
 * @since 1.0.0
 */
public enum class Durability {
    /**
     * The directory that holds the target is flushed after the rename, so the new content survives a crash of the
     * operating system or a loss of power once the write returned. The default.
     *
     * @since 1.0.0
     */
    Durable,

    /**
     * The directory is not flushed after the rename. A crash of the operating system may then leave the old content
     * in place, never a part of the new one. Suited to caches and other data that can be rebuilt.
     *
     * @since 1.0.0
     */
    Fast,
}
