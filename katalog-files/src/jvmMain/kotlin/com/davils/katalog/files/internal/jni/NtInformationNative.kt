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

package com.davils.katalog.files.internal.jni

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer

@DavilsPlatformBinding
internal object NtInformationNative {
    @JvmStatic
    external fun stat(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun identify(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun readDirectory(handle: Long, buffer: ByteBuffer, length: Int, isRestarting: Boolean): Long

    @JvmStatic
    external fun rename(handle: Long, targetParent: Long, name: ByteBuffer, characters: Int, isReplacing: Boolean): Long

    @JvmStatic
    external fun link(handle: Long, targetParent: Long, name: ByteBuffer, characters: Int): Long

    @JvmStatic
    external fun dispose(handle: Long): Long

    @JvmStatic
    external fun readReparse(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun writeReparse(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun setBasic(handle: Long, creation: Long, lastAccess: Long, lastWrite: Long, attributes: Int): Long

    @JvmStatic
    external fun ownerSid(handle: Long, buffer: ByteBuffer, characters: Int): Long
}
