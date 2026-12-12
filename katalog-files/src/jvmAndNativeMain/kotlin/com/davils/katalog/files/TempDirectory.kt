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

import com.davils.katalog.files.internal.disk.Spot
import com.davils.katalog.files.internal.disk.Trees
import com.davils.katalog.files.internal.disk.orThrow

/**
 * A temporary directory of a [Disk], created by [Disk.tempDirectory] and deleted with everything in it by [close]:
 * `disk.tempDirectory(prefix = "build-").use { directory -> }`.
 *
 * It is a [DiskDirectory] in every other respect. [close] deletes in the calling thread, without suspending; code
 * that runs in coroutines prefers [Disk.withTempDirectory], which deletes in the context of the disk.
 *
 * @since 2.0.0
 */
public class TempDirectory internal constructor(spot: Spot) : DiskDirectory(spot), AutoCloseable {
    /**
     * Deletes the directory with everything in it, never following a symbolic link; closing it again changes nothing.
     *
     * @throws FileException if a deletion fails or a limit of [DiskLimits] is reached, with [FileOperation.Delete].
     * @since 2.0.0
     */
    override fun close() {
        Trees.deleted(spot).orThrow(path, FileOperation.Delete)
    }
}
