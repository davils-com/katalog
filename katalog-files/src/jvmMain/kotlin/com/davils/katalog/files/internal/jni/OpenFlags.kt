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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.internal.disk.OpenRequest

internal object OpenFlags {
    const val READ: Int = 0x1
    const val WRITE: Int = 0x2
    const val APPEND: Int = 0x4
    const val CREATE: Int = 0x8
    const val EXCLUSIVE: Int = 0x10
    const val TRUNCATE: Int = 0x20
    const val SYNC: Int = 0x40
    const val DATA_SYNC: Int = 0x80
    const val NO_FOLLOW: Int = 0x100
    const val DIRECTORY: Int = 0x200

    fun directory(isFollowingLinks: Boolean): Int = READ or DIRECTORY or noFollow(isFollowingLinks)

    fun of(request: OpenRequest): Int {
        val options = listOf(
            READ to request.isReading,
            WRITE to request.isWriting,
            APPEND to request.isAppending,
            CREATE to request.isCreating,
            EXCLUSIVE to request.isExclusive,
            TRUNCATE to request.isTruncating,
            SYNC to request.isSyncing,
            DATA_SYNC to request.isDataSyncing,
            NO_FOLLOW to !request.isFollowingLinks,
        )
        return options.fold(initial = 0) { flags, [flag, isSet] -> flags or (flag.takeIf { isSet } ?: 0) }
    }

    private fun noFollow(isFollowingLinks: Boolean): Int = NO_FOLLOW.takeUnless { isFollowingLinks } ?: 0
}
