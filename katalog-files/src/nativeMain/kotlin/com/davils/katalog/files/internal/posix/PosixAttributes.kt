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

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.internal.disk.FileTimes

internal object PosixAttributes {
    fun of(stat: PosixStat, system: PosixSystem): FileAttributes = FileAttributes(
        type = stat.type,
        size = stat.size,
        times = FileTimes(lastModified = stat.lastModified, lastAccess = stat.lastAccess, creation = stat.creation),
        key = FileKey("${stat.device}:${stat.inode}"),
        permissions = PosixPermission.of(stat.mode),
        owner = system.userName(stat.user) ?: stat.user.toString(),
        group = system.groupName(stat.group) ?: stat.group.toString(),
        dosAttributes = null,
        linkCount = stat.linkCount,
    )
}
