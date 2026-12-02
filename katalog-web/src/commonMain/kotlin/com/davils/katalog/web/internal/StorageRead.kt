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

internal sealed class StorageRead {
    internal data class Found(val value: String) : StorageRead()

    internal data object Absent : StorageRead()

    internal data object TooLong : StorageRead()

    internal data class Failed(val failure: BrowserFailure) : StorageRead()

    internal companion object {
        private val decoders: Map<Char, (String) -> StorageRead> = mapOf(
            '0' to ::Found,
            '1' to { _ -> Absent },
            '2' to { _ -> TooLong },
            '3' to { name -> Failed(browserFailureOf(name)) },
        )

        private val unknown: (String) -> StorageRead = { _ -> Failed(BrowserFailure.Failed) }

        fun decoded(text: String?): StorageRead {
            val status = text?.firstOrNull() ?: return Failed(BrowserFailure.Unavailable)
            val decode = decoders[status] ?: unknown
            return decode(text.substring(startIndex = 1))
        }
    }
}
