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

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.internal.disk.Raw

internal interface PosixIo {
    fun stat(descriptor: Int): Raw<PosixStat>

    fun read(descriptor: Int, position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int>

    fun write(descriptor: Int, position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int>

    fun append(descriptor: Int, source: ByteArray, offset: Int, length: Int): Raw<Int>

    fun truncate(descriptor: Int, size: Long): Raw<Unit>

    fun changeMode(descriptor: Int, mode: Int): Raw<Unit>

    fun sync(descriptor: Int, isMetadata: Boolean): Raw<Unit>

    fun tryLock(descriptor: Int, position: Long, size: Long, isShared: Boolean): Raw<Boolean>

    fun unlock(descriptor: Int, position: Long, size: Long): Raw<Unit>

    fun close(descriptor: Int)
}
