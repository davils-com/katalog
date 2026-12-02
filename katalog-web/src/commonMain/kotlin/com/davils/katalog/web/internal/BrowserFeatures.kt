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

package com.davils.katalog.web.internal

internal data class BrowserFeatures(
    val hasWebStorage: Boolean,
    val hasStorageManager: Boolean,
    val hasDirectory: Boolean,
    val hasWritable: Boolean,
    val hasSyncAccess: Boolean,
    val hasMove: Boolean,
    val hasLocks: Boolean,
    val hasBroadcast: Boolean,
    val hasObserver: Boolean,
) {
    val hasFileSystem: Boolean get() = hasDirectory && hasWritable

    internal companion object {
        const val WEB_STORAGE: Int = 1
        const val STORAGE_MANAGER: Int = 2
        const val DIRECTORY: Int = 4
        const val WRITABLE: Int = 8
        const val SYNC_ACCESS: Int = 16
        const val MOVE: Int = 32
        const val LOCKS: Int = 64
        const val BROADCAST: Int = 128
        const val OBSERVER: Int = 256

        val NONE: BrowserFeatures = decoded(0)

        fun decoded(mask: Int): BrowserFeatures = BrowserFeatures(
            hasWebStorage = mask.has(WEB_STORAGE),
            hasStorageManager = mask.has(STORAGE_MANAGER),
            hasDirectory = mask.has(DIRECTORY),
            hasWritable = mask.has(WRITABLE),
            hasSyncAccess = mask.has(SYNC_ACCESS),
            hasMove = mask.has(MOVE),
            hasLocks = mask.has(LOCKS),
            hasBroadcast = mask.has(BROADCAST),
            hasObserver = mask.has(OBSERVER),
        )

        private fun Int.has(bit: Int): Boolean = this and bit != 0
    }
}
