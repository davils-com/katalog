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

internal object Reading {
    fun opened(spot: Spot): Raw<FileHandle> =
        spot.inspected { parent, name -> parent.openFile(name, OpenRequest.read(spot.isFollowingReads)) }

    fun <T> using(spot: Spot, action: (FileHandle) -> Raw<T>): Raw<T> = opened(
        spot,
    ).then { handle -> handle.using(action) }

    fun bytes(spot: Spot): Raw<ByteArray> = using(spot) { handle -> Transfers.readAll(handle, spot.limits.readLimit) }

    fun text(spot: Spot): Raw<String> = bytes(spot).then(Texts::decoded)

    fun firstDifference(first: Spot, second: Spot): Raw<Long?> {
        if (first == second) return Raw.Ok(null)
        val mismatch = using(
            first,
        ) { left -> using(second) { right -> Transfers.mismatch(first = left, second = right) } }
        return mismatch.map { position -> position.takeIf { found -> found >= 0 } }
    }
}
