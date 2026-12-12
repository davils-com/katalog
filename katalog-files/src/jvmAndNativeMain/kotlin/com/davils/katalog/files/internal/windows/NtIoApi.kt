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

package com.davils.katalog.files.internal.windows

internal interface NtIoApi {
    fun read(handle: Long, position: Long, target: ByteArray, offset: Int, length: Int): Long

    fun write(handle: Long, position: Long, source: ByteArray, offset: Int, length: Int): Long

    fun flush(handle: Long): Long

    fun truncate(handle: Long, size: Long): Long

    fun lock(handle: Long, position: Long, size: Long, isExclusive: Boolean): Long

    fun unlock(handle: Long, position: Long, size: Long): Long
}
