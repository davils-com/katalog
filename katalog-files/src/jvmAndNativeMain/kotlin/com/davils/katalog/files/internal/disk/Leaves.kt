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

internal object Leaves {
    fun fileCopied(
        source: Copied,
        target: Copied,
        attributes: FileAttributes,
        isReplacing: Boolean,
        isKeeping: Boolean,
    ): Raw<Unit> {
        val permissions = attributes.permissions.takeIf { isKeeping }
        val stage = Stage(parent = target.parent, name = target.name, permissions = permissions, isKeeping = isKeeping)
        val reading = OpenRequest.read(isFollowingLinks = source.isFollowing)
        val copied = source.parent.openFile(source.name, reading).then { from ->
            from.using { opened ->
                stage.committed(isReplacing) { to -> Transfers.copied(from = opened, to = to) }
            }
        }
        return copied.then { timesKept(target = target, attributes = attributes, isKeeping = isKeeping) }
    }

    fun linkCopied(source: Copied, target: Copied): Raw<Unit> =
        source.parent.readSymbolicLink(source.name).then { text ->
            target.parent.createSymbolicLink(name = target.name, target = text)
        }

    fun timesKept(target: Copied, attributes: FileAttributes, isKeeping: Boolean): Raw<Unit> {
        if (!isKeeping) return done
        val change = TimesChange(
            lastModified = attributes.lastModified,
            lastAccess = attributes.lastAccess,
            creation = null,
        )
        return target.parent.setTimes(target.name, change, isFollowingLinks = false)
    }

    class Copied(val parent: DirectoryHandle, val name: String, val isFollowing: Boolean = false)
}
