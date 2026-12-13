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

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.OpenOption

internal class Updater(private val limit: Int, private val transform: (String) -> String) {
    private val request = OpenRequest.of(
        options = setOf(OpenOption.Read, OpenOption.Write, OpenOption.NoFollowLinks),
        permissions = null,
    )
    private val whole = LockRange(position = 0, size = Long.MAX_VALUE, isShared = false)

    fun attempted(spot: Spot): Raw<String?> {
        if (!spot.backend.isReplacingOpenFiles) return FileError.Unsupported.failed()
        return locked(spot)
    }

    private fun locked(spot: Spot): Raw<String?> = spot.located { parent, name ->
        parent.openFile(name, request).then { handle ->
            handle.using { opened ->
                opened.attributes().then { found ->
                    reserved(parent = parent, name = name, handle = opened, found = found)
                }
            }
        }
    }

    private fun reserved(
        parent: DirectoryHandle,
        name: String,
        handle: FileHandle,
        found: FileAttributes,
    ): Raw<String?> {
        val outcome = LockTable.reserve(found.key, whole).then {
            try {
                locked(parent = parent, name = name, handle = handle, found = found)
            } finally {
                found.key?.let { known -> LockTable.free(known, whole) }
            }
        }
        return outcome.recover(FileError.Locked) { Raw.Ok(null) }
    }

    private fun locked(parent: DirectoryHandle, name: String, handle: FileHandle, found: FileAttributes): Raw<String?> =
        handle.tryLock(position = whole.position, size = whole.size, isShared = false).then { held ->
            held?.let { lock ->
                try {
                    current(parent = parent, name = name, handle = handle, found = found)
                } finally {
                    lock.release()
                }
            } ?: Raw.Ok(null)
        }

    private fun current(
        parent: DirectoryHandle,
        name: String,
        handle: FileHandle,
        found: FileAttributes,
    ): Raw<String?> {
        val now = parent.attributes(name, isFollowingLinks = false).valueOrNull()
        val isStale = found.key != null && now?.key != found.key
        if (isStale) return Raw.Ok(null)
        val text = Transfers.readAll(handle, limit).then(Texts::decoded)
        return text.then { old ->
            val updated = transform(old)
            val replacement = Texts.encoded(updated).then { bytes ->
                replaced(parent = parent, name = name, found = found, bytes = bytes)
            }
            replacement.map { updated }
        }
    }

    private fun replaced(parent: DirectoryHandle, name: String, found: FileAttributes, bytes: ByteArray): Raw<Unit> =
        Writing.replaced(parent = parent, name = name, found = found) { target ->
            Transfers.written(to = target, position = 0, source = bytes, isAppending = false)
        }
}
