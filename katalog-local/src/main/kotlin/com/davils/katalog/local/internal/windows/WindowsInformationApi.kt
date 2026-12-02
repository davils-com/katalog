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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.local.internal.windows

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer

internal interface WindowsInformationApi {
    fun stat(handle: Long, buffer: ByteBuffer): NativeResult

    fun identify(handle: Long, buffer: ByteBuffer): NativeResult

    fun readDirectory(handle: Long, buffer: ByteBuffer, length: Int, restart: Boolean): NativeResult

    fun rename(handle: Long, targetParent: Long, name: ByteBuffer, nameLength: Int, replaces: Boolean): NativeResult

    fun dispose(handle: Long): NativeResult

    fun readReparse(handle: Long, buffer: ByteBuffer, length: Int): NativeResult

    fun writeReparse(handle: Long, buffer: ByteBuffer, length: Int): NativeResult

    fun setAttributes(handle: Long, attributes: Int): NativeResult

    fun ownerSid(handle: Long, buffer: ByteBuffer, length: Int): NativeResult
}
