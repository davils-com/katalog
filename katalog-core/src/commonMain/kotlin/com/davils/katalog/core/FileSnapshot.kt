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

package com.davils.katalog.core

import com.davils.katalog.core.internal.snapshot.Snapshot
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme

/**
 * What a file system has seen of its mounts: the entries its listings, refreshes and own operations recorded.
 *
 * Reading the snapshot never calls a provider. It holds at most the nodes its file system was built with; when it
 * grows past them, it drops the entries of the directories read least recently, a few at a time, and keeps their
 * stamps for a bounded while, so a directory listed again does not report its entries as new.
 *
 * @since 1.0.0
 */
public class FileSnapshot internal constructor(private val snapshot: Snapshot) {
    /**
     * The version of the snapshot, which grows with every change it records.
     *
     * @since 1.0.0
     */
    public val version: Long get() = snapshot.version

    /**
     * The number of entries the snapshot holds, the roots of the mounts included.
     *
     * @since 1.0.0
     */
    public val size: Int get() = snapshot.nodeCount

    /**
     * The roots of the mounts.
     *
     * @since 1.0.0
     */
    public val roots: List<FileEntry>
        get() = snapshot
            .locked { rootRefs().mapNotNull { ref -> entryAt(resolve(ref)) } }
            .map { facts -> FileEntry(snapshot, facts) }

    /**
     * Returns the entry at [path] as the snapshot holds it, or `null` if it holds none.
     *
     * @param path the path.
     * @return the entry, or `null`.
     * @since 1.0.0
     */
    public fun find(path: Path): FileEntry? =
        snapshot.locked { entryAt(find(path)) }?.let { facts -> FileEntry(snapshot, facts) }

    /**
     * Returns the root of the mount [scheme], or `null` if no mount holds it.
     *
     * @param scheme the scheme.
     * @return the root, or `null`.
     * @since 1.0.0
     */
    public fun root(scheme: Scheme): FileEntry? = find(Path.root(scheme))

    /**
     * Returns the size and the version of the snapshot.
     *
     * @return the snapshot.
     * @since 1.0.0
     */
    override fun toString(): String = "FileSnapshot(version=$version, size=$size)"
}
