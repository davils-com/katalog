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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileOperation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration

internal object Following {
    fun lines(spot: Spot, isFromStart: Boolean, interval: Duration): Flow<String> = flow {
        var state = spot.run(FileOperation.Read) { opened(spot, isFromStart) }
        try {
            while (true) {
                var line = spot.run(FileOperation.Read) { state.reader.next(isFinal = false) }
                while (line != null) {
                    emit(line)
                    line = spot.run(FileOperation.Read) { state.reader.next(isFinal = false) }
                }
                delay(interval)
                state = spot.run(FileOperation.Read) { checked(spot, state) }
            }
        } finally {
            state.handle.close()
        }
    }

    fun lines(spot: Spot): Flow<String> = flow {
        val handle = spot.run(FileOperation.Read) { Reading.opened(spot) }
        try {
            val reader = LineReader(handle = handle, limit = spot.limits.lineLimit, start = 0)
            var line = spot.run(FileOperation.Read) { reader.next(isFinal = true) }
            while (line != null) {
                emit(line)
                line = spot.run(FileOperation.Read) { reader.next(isFinal = true) }
            }
        } finally {
            handle.close()
        }
    }

    private fun opened(spot: Spot, isFromStart: Boolean, start: Long? = null): Raw<State> =
        Reading.opened(spot).then { handle ->
            val found = handle.attributes()
            if (found is Raw.Failed) handle.close()
            found.map { attributes ->
                val position = start ?: 0L.takeIf { isFromStart } ?: attributes.size
                State(handle, LineReader(handle, spot.limits.lineLimit, position), attributes.key)
            }
        }

    private fun checked(spot: Spot, state: State): Raw<State> {
        val found = Inspections.attributes(spot, spot.isFollowingReads).orNullIfMissing()
        return found.then { attributes ->
            val isRotated = attributes?.key != null && attributes.key != state.key
            val isTruncated = attributes != null && attributes.size < state.reader.position
            if (isTruncated && !isRotated) state.reader.restarted(start = 0)
            when (isRotated) {
                true -> rotated(spot, state)
                false -> Raw.Ok(state)
            }
        }
    }

    private fun rotated(spot: Spot, state: State): Raw<State> {
        val next = opened(spot = spot, isFromStart = true, start = 0)
        if (next is Raw.Ok) state.handle.close()
        return next.recover(FileError.NotFound) { Raw.Ok(state) }
    }

    private class State(val handle: FileHandle, val reader: LineReader, val key: FileKey?)
}
