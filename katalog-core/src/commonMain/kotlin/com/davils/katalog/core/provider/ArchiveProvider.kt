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

package com.davils.katalog.core.provider

/**
 * A [FileProvider] of the entries of an archive that an [ArchiveOpener] returns and that tells how many entries it
 * left out.
 *
 * An archive is read entry by entry against its limits; an entry whose name is unsafe, such as one that would leave
 * the archive or is longer than its limits allow, is left out instead of extracted. When a file system opens an
 * archive whose provider implements this interface, for a mount of an archive or for a path that lies in one, it
 * reports the entries left out once per opening: as a [com.davils.katalog.core.FileSystemEvent.EntriesSkipped], as
 * one refusal of the reason `unsafe_entry` each on the meter `katalog.refusals` and as a record of the logger
 * `access`, never with the names of the entries. [com.davils.katalog.core.mount.Mount.skippedEntries] tells the
 * count of a mounted archive. A provider that does not implement it is reported as an archive without skipped entries.
 *
 * @since 2.0.0
 */
public interface ArchiveProvider : FileProvider {
    /**
     * The number of entries of the archive the provider left out; `0` when it shows every entry.
     *
     * @since 2.0.0
     */
    public val skippedEntries: Int
}
