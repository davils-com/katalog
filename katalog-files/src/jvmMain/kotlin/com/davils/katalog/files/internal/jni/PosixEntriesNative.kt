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
internal object PosixEntriesNative {
    @JvmStatic
    external fun openDirectory(path: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun searchDirectory(path: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun openAt(directory: Long, name: ByteBuffer, nameLength: Int, flags: Int, mode: Int): Long

    @JvmStatic
    external fun statAt(
        directory: Long,
        name: ByteBuffer,
        nameLength: Int,
        isFollowingLinks: Boolean,
        record: ByteBuffer,
    ): Long

    @JvmStatic
    external fun makeDirectoryAt(directory: Long, name: ByteBuffer, nameLength: Int, mode: Int): Long

    @JvmStatic
    external fun symbolicLinkAt(
        target: ByteBuffer,
        targetLength: Int,
        directory: Long,
        name: ByteBuffer,
        nameLength: Int,
    ): Long

    @JvmStatic
    external fun linkAt(
        sourceDirectory: Long,
        sourceName: ByteBuffer,
        sourceLength: Int,
        directory: Long,
        name: ByteBuffer,
        nameLength: Int,
    ): Long

    @JvmStatic
    external fun readLinkAt(directory: Long, name: ByteBuffer, nameLength: Int, buffer: ByteBuffer, capacity: Int): Long

    @JvmStatic
    external fun unlinkAt(directory: Long, name: ByteBuffer, nameLength: Int, isDirectory: Boolean): Long

    @JvmStatic
    external fun renameAt(
        directory: Long,
        name: ByteBuffer,
        nameLength: Int,
        targetDirectory: Long,
        targetName: ByteBuffer,
        targetLength: Int,
        isExclusive: Boolean,
    ): Long

    @JvmStatic
    external fun accessAt(directory: Long, name: ByteBuffer, nameLength: Int, mode: Int): Long

    @JvmStatic
    external fun changeModeAt(
        directory: Long,
        name: ByteBuffer,
        nameLength: Int,
        mode: Int,
        isFollowingLinks: Boolean,
    ): Long

    @JvmStatic
    external fun changeOwnerAt(
        directory: Long,
        name: ByteBuffer,
        nameLength: Int,
        user: Int,
        group: Int,
        isFollowingLinks: Boolean,
    ): Long

    @JvmStatic
    external fun setTimesAt(
        directory: Long,
        name: ByteBuffer,
        nameLength: Int,
        accessSeconds: Long,
        accessNanos: Long,
        modifiedSeconds: Long,
        modifiedNanos: Long,
        isFollowingLinks: Boolean,
    ): Long

    @JvmStatic
    external fun openListing(directory: Long): Long

    @JvmStatic
    external fun readListing(listing: Long, buffer: ByteBuffer, capacity: Int): Long

    @JvmStatic
    external fun closeListing(listing: Long): Long
}
