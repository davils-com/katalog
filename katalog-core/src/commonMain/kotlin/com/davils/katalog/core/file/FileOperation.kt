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

package com.davils.katalog.core.file

/**
 * What an operation does to an entry, the unit that access rules allow or deny.
 *
 * @property isMutating whether the operation changes the file system, which a read-only mount refuses.
 * @since 1.0.0
 */
public enum class FileOperation(public val isMutating: Boolean) {
    /**
     * Reading the content, the attributes, the permissions, the owner or the target of a link.
     *
     * @since 1.0.0
     */
    Read(isMutating = false),

    /**
     * Listing the entries of a directory, also while a refresh or a walk descends.
     *
     * @since 1.0.0
     */
    List(isMutating = false),

    /**
     * Watching the changes below a path.
     *
     * @since 1.0.0
     */
    Watch(isMutating = false),

    /**
     * Writing the content or the permissions of a file.
     *
     * @since 1.0.0
     */
    Write(isMutating = true),

    /**
     * Creating a directory, a symbolic link or the target of a copy or a move.
     *
     * @since 1.0.0
     */
    Create(isMutating = true),

    /**
     * Deleting an entry.
     *
     * @since 1.0.0
     */
    Delete(isMutating = true),

    /**
     * Moving an entry away from its path; the target of the move needs [Create].
     *
     * @since 1.0.0
     */
    Move(isMutating = true),

    /**
     * Taking a lock on an entry.
     *
     * @since 1.0.0
     */
    Lock(isMutating = true),
}
