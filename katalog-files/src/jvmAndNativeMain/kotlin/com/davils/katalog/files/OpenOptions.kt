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

import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.kore.core.annotation.DavilsDsl

/**
 * Declares how [DiskFile.open] opens a [FileChannel]: `open { read(); write(); create() }`.
 *
 * Without a declaration the file is opened for reading. A channel that writes never follows a symbolic link at the
 * last name of its path, and [createNew] never opens an existing entry, a link included.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class OpenOptions internal constructor() {
    private val options: MutableSet<OpenOption> = LinkedHashSet()
    private var isOwnerOnly: Boolean = false

    /**
     * Opens the file for reading.
     *
     * @since 2.0.0
     */
    public fun read() {
        options.add(OpenOption.Read)
    }

    /**
     * Opens the file for writing at positions.
     *
     * @since 2.0.0
     */
    public fun write() {
        options.add(OpenOption.Write)
    }

    /**
     * Opens the file for writing at its end, whatever position a write gives.
     *
     * @since 2.0.0
     */
    public fun append() {
        options.add(OpenOption.Append)
    }

    /**
     * Creates the file when it is missing; implies [write] unless [append] is given.
     *
     * @since 2.0.0
     */
    public fun create() {
        options.add(OpenOption.Create)
    }

    /**
     * Creates the file and fails with [FileError.AlreadyExists] when an entry is in its place; implies [write].
     *
     * @since 2.0.0
     */
    public fun createNew() {
        options.add(OpenOption.CreateNew)
    }

    /**
     * Cuts an existing file to nothing when it is opened for writing.
     *
     * @since 2.0.0
     */
    public fun truncate() {
        options.add(OpenOption.Truncate)
    }

    /**
     * Makes a file the call creates accessible only to its owner on POSIX, `rw-------`. Windows ignores it.
     *
     * @since 2.0.0
     */
    public fun ownerOnly() {
        isOwnerOnly = true
    }

    internal fun request(isFollowingReads: Boolean): OpenRequest {
        val isCreating = OpenOption.Create in options || OpenOption.CreateNew in options
        val isWriting = isCreating && OpenOption.Append !in options
        val declared = options + setOfNotNull(OpenOption.Write.takeIf { isWriting })
        val isChanging = OpenOption.Write in declared || OpenOption.Append in declared
        val all = declared + setOfNotNull(OpenOption.NoFollowLinks.takeIf { isChanging || !isFollowingReads })
        val permissions = PosixPermission.OWNER_ONLY_FILE.takeIf { isOwnerOnly }
        return OpenRequest.of(all, permissions)
    }
}
