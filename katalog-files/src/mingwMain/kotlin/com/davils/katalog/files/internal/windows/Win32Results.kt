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

@file:OptIn(ExperimentalForeignApi::class, DavilsInternal::class)

package com.davils.katalog.files.internal.windows

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointed
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.toCPointer
import platform.windows.GetLastError

@DavilsPlatformBinding
internal object Win32Results {
    const val INVALID_PARAMETER: Long = 87
    const val INSUFFICIENT_BUFFER: Long = 122
    const val PROCEDURE_NOT_FOUND: Long = 127
    const val NO_MORE_FILES: Long = 18
    const val FILENAME_TOO_LONG: Long = 206
    const val IO_STATUS_SIZE: Int = 16
    private const val GENERAL_FAILURE: Long = 31
    private const val BYTE_MASK: Long = 0xFF

    fun lastError(): Long {
        val code = GetLastError().toLong()
        return -(code.takeIf { found -> found > 0 } ?: GENERAL_FAILURE)
    }

    fun checked(isDone: Boolean, value: Long = 0): Long = value.takeIf { isDone } ?: lastError()

    fun status(status: Int, value: Long = 0): Long {
        if (status >= 0) return value
        val code = NtLibrary.statusToError?.invoke(status)?.toLong() ?: GENERAL_FAILURE
        return -(code.takeIf { found -> found > 0 } ?: GENERAL_FAILURE)
    }

    fun refused(code: Long): Long = -code

    fun transferred(status: Int, block: CPointer<ByteVar>): Long = status(status, value = information(block))

    fun handleOf(value: Long): CPointer<CPointed>? = value.toCPointer()

    fun fitted(text: CPointer<UShortVar>, count: Int, target: ByteArray): Long {
        if (count <= 0) return lastError()
        val isFitting = count < target.size / Short.SIZE_BYTES
        if (isFitting) copied(text, count, target)
        return count.toLong().takeIf { isFitting } ?: refused(INSUFFICIENT_BUFFER)
    }

    fun put(target: CPointer<ByteVar>, offset: Int, value: Long, size: Int) {
        repeat(size) { index ->
            val shift = index * Byte.SIZE_BITS
            target[offset + index] = (value ushr shift and BYTE_MASK).toByte()
        }
    }

    private fun information(block: CPointer<ByteVar>): Long = block.reinterpret<LongVar>()[1]

    private fun copied(text: CPointer<UShortVar>, count: Int, target: ByteArray) {
        repeat(count) { index ->
            val unit = text[index].toInt()
            target[index * Short.SIZE_BYTES] = unit.toByte()
            target[index * Short.SIZE_BYTES + 1] = (unit shr Byte.SIZE_BITS).toByte()
        }
    }
}
