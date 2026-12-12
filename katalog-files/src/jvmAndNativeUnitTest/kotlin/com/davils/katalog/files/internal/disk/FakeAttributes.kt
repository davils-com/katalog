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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import com.davils.katalog.files.PosixPermission
import kotlin.time.Instant

private val EPOCH: Instant = Instant.fromEpochSeconds(0)

internal val EPOCH_TIMES: FileTimes = FileTimes(lastModified = EPOCH, lastAccess = EPOCH, creation = null)

internal fun attributesOf(
    type: FileType = FileType.RegularFile,
    key: FileKey? = null,
    permissions: Set<PosixPermission>? = null,
    dosAttributes: Set<DosAttribute>? = null,
): FileAttributes = FileAttributes(
    type = type,
    size = 0,
    times = EPOCH_TIMES,
    key = key,
    permissions = permissions,
    owner = null,
    group = null,
    dosAttributes = dosAttributes,
    linkCount = null,
)

internal fun FileAttributes.altered(
    type: FileType = this.type,
    key: FileKey? = this.key,
    permissions: Set<PosixPermission>? = this.permissions,
): FileAttributes = FileAttributes(
    type = type,
    size = size,
    times = times,
    key = key,
    permissions = permissions,
    owner = owner,
    group = group,
    dosAttributes = dosAttributes,
    linkCount = linkCount,
)
