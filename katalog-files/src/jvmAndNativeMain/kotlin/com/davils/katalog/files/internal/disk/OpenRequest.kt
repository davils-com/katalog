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

import com.davils.katalog.files.OpenOption
import com.davils.katalog.files.PosixPermission

internal data class OpenRequest(
    val isReading: Boolean,
    val isWriting: Boolean,
    val isAppending: Boolean,
    val isCreating: Boolean,
    val isExclusive: Boolean,
    val isTruncating: Boolean,
    val isSyncing: Boolean,
    val isDataSyncing: Boolean,
    val isFollowingLinks: Boolean,
    val permissions: Set<PosixPermission>?,
) {
    companion object {
        fun read(isFollowingLinks: Boolean): OpenRequest {
            val options = setOfNotNull(OpenOption.Read, OpenOption.NoFollowLinks.takeUnless { isFollowingLinks })
            return of(options, permissions = null)
        }

        fun createNew(permissions: Set<PosixPermission>?): OpenRequest =
            of(setOf(OpenOption.Write, OpenOption.CreateNew), permissions)

        fun of(options: Set<OpenOption>, permissions: Set<PosixPermission>?): OpenRequest {
            val isAppending = OpenOption.Append in options
            val isWriting = OpenOption.Write in options || isAppending
            val isExclusive = OpenOption.CreateNew in options
            return OpenRequest(
                isReading = OpenOption.Read in options || !isWriting,
                isWriting = isWriting,
                isAppending = isAppending,
                isCreating = isWriting && (OpenOption.Create in options || isExclusive),
                isExclusive = isWriting && isExclusive,
                isTruncating = isWriting && OpenOption.Truncate in options && !isAppending,
                isSyncing = OpenOption.Sync in options,
                isDataSyncing = OpenOption.DataSync in options,
                isFollowingLinks = OpenOption.NoFollowLinks !in options && !isExclusive,
                permissions = permissions,
            )
        }
    }
}
