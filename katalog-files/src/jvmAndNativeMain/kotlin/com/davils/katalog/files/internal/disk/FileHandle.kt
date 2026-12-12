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

internal interface FileHandle {
    fun read(position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int>

    fun write(position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int>

    fun append(source: ByteArray, offset: Int, length: Int): Raw<Int>

    fun size(): Raw<Long>

    fun truncate(size: Long): Raw<Unit>

    fun sync(isMetadata: Boolean): Raw<Unit>

    fun attributes(): Raw<FileAttributes>

    fun tryLock(position: Long, size: Long, isShared: Boolean): Raw<LockHandle?>

    fun close()
}
