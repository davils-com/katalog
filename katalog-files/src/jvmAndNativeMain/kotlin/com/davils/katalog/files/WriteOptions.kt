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
 * Declares how [DiskFile.write] writes: `write(text) { createParents(); ownerOnly(); ifExists(Existing.Fail) }`.
 *
 * Without a declaration a write is atomic and durable: the content goes to a new file with an unpredictable name next
 * to the target, created without following a link, is flushed, renamed over the target, and the directory is flushed,
 * so that readers see the old content or the new one and the new content survives a crash once the call returns. A
 * replaced file keeps its POSIX permissions.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class WriteOptions internal constructor() {
    internal var isCreatingParents: Boolean = false
    internal var isOwnerOnly: Boolean = false
    internal var existing: Existing = Existing.Replace
    internal var isFast: Boolean = false

    /**
     * Creates every missing directory on the way to the file first.
     *
     * @since 2.0.0
     */
    public fun createParents() {
        isCreatingParents = true
    }

    /**
     * Makes the file, and the directories [createParents] creates, accessible only to its owner on POSIX: `rw-------`
     * and `rwx------`. Windows ignores it.
     *
     * @since 2.0.0
     */
    public fun ownerOnly() {
        isOwnerOnly = true
    }

    /**
     * Declares what happens when the file exists: [Existing.Replace] by default.
     *
     * @param existing what happens to an existing file.
     * @since 2.0.0
     */
    public fun ifExists(existing: Existing) {
        this.existing = existing
    }

    /**
     * Writes in place, without staging and without flushing: faster, but a reader may see part of the content and a
     * crash may lose it. The file is still opened without following a link.
     *
     * @since 2.0.0
     */
    public fun fast() {
        isFast = true
    }
}
