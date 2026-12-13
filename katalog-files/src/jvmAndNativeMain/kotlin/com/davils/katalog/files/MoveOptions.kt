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

import com.davils.kore.core.annotation.DavilsDsl

/**
 * Declares how `moveTo` moves an entry: `moveTo(target) { overwrite(); allowCopy() }`.
 *
 * Without a declaration a move never replaces an entry at its target: it refuses one with [FileError.AlreadyExists]
 * and a target on another file store with [FileError.CrossDevice]. It is one rename of the operating system that
 * refuses an existing target, `renameat2` with `RENAME_NOREPLACE` on Linux, `renameatx_np` with `RENAME_EXCL` on macOS
 * and the native API on Windows. On a Linux file system that refuses the flag, a regular file is moved by a hard
 * link at its target, which refuses an existing entry atomically, followed by the removal of its old name; a file
 * system without hard links, a directory and a link fail there with [FileError.Unsupported], which are never moved
 * by a check followed by a rename that could replace what appears in between.
 *
 * Under the JDK without the native library every step goes through the path of the directories. On Windows the JDK
 * renames with `MoveFileEx` without `MOVEFILE_REPLACE_EXISTING`, which refuses an existing entry atomically, for
 * every kind of entry; a target on another volume is refused with [FileError.CrossDevice] before the rename. On
 * Linux and macOS a regular file is moved by a hard link as above and fails with [FileError.Unsupported] where the
 * file system has no hard links. A directory first reserves its target by creating an empty directory there, which
 * fails atomically on an existing entry, and is then renamed over that reservation; a rename replaces only an empty
 * directory, so a concurrent actor can at worst have an empty directory of their own replaced that took the place of
 * the reservation, never a directory with entries, a file or a link. If the rename fails, the reservation is removed
 * only while it is still the empty directory with the [FileKey] it was created with. A symbolic link is created anew
 * at its target, which fails atomically on an existing entry, with the target text of the old link, which is then
 * removed; if that removal fails, the new link is removed again while it keeps its [FileKey], and the move fails.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class MoveOptions internal constructor() {
    internal var isOverwriting: Boolean = false
    internal var isCopyAllowed: Boolean = false
    internal var isCreatingParents: Boolean = false

    /**
     * Replaces a file, a link or an empty directory at the target.
     *
     * @since 2.0.0
     */
    public fun overwrite() {
        isOverwriting = true
    }

    /**
     * Copies and deletes when the target lies on another file store, keeping the attributes; such a move is not
     * atomic, and a failure of the deletion removes the copy again.
     *
     * @since 2.0.0
     */
    public fun allowCopy() {
        isCopyAllowed = true
    }

    /**
     * Creates every missing directory on the way to the target first.
     *
     * @since 2.0.0
     */
    public fun createParents() {
        isCreatingParents = true
    }
}
