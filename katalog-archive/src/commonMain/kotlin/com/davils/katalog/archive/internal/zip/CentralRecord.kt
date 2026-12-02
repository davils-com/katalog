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

package com.davils.katalog.archive.internal.zip

internal class CentralRecord(
    val position: Int,
    val flags: Int,
    val method: Int,
    val modifiedEpochSeconds: Long,
    val crc: Int,
    val compressedSize: Long,
    val size: Long,
    val headerOffset: Long,
    private val name: ByteArray,
) {
    val nameLength: Int get() = name.size

    val hasDescriptor: Boolean get() = flags and ZipFormat.FLAG_DESCRIPTOR != 0

    val isUtf8: Boolean get() = flags and ZipFormat.FLAG_UTF8 != 0

    fun nameMatches(other: ByteArray): Boolean = name.contentEquals(other)

    fun decodedName(): DecodedName = NameDecoding.decode(bytes = name, isUtf8 = isUtf8)
}
