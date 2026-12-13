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
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll

private const val TARGET: String = "C:\\data\\target"
private const val NT_TARGET: String = """\??\C:\data\target"""
private const val UNKNOWN_TAG: Long = 0x80000017
private const val SYMLINK_FIXED: Int = 12
private const val MOUNT_FIXED: Int = 8
private const val HEADER: Int = 8
private const val MAX_RANDOM: Int = 64
private const val SUBSTITUTE_LENGTH_FIELD: Int = 2
private const val PRINT_OFFSET_FIELD: Int = 4
private const val PRINT_LENGTH_FIELD: Int = 6

class ReparsePointsTest : FunSpec({
    context("reading the target of a reparse point") {
        test("takes the printed name of a symbolic link") {
            val data = reparseData(
                tag = ReparsePoints.SYMLINK_TAG,
                fixed = SYMLINK_FIXED,
                substitute = NT_TARGET,
                printed = TARGET,
            )

            ReparsePoints.target(data, data.size).valueOrNull() shouldBe TARGET
        }

        test("takes the substituted name without its prefix when nothing is printed") {
            val data = reparseData(
                tag = ReparsePoints.SYMLINK_TAG,
                fixed = SYMLINK_FIXED,
                substitute = NT_TARGET,
                printed = "",
            )

            ReparsePoints.target(data, data.size).valueOrNull() shouldBe TARGET
        }

        test("reads a junction, whose names start earlier") {
            val data = reparseData(
                tag = ReparsePoints.MOUNT_POINT_TAG,
                fixed = MOUNT_FIXED,
                substitute = NT_TARGET,
                printed = TARGET,
            )

            ReparsePoints.target(data, data.size).valueOrNull() shouldBe TARGET
        }

        test("reports another kind of reparse point as no link") {
            val data = reparseData(tag = UNKNOWN_TAG, fixed = SYMLINK_FIXED, substitute = NT_TARGET, printed = TARGET)

            ReparsePoints.target(data, data.size).errorOrNull() shouldBe FileError.NotLink
        }
    }

    context("hostile data") {
        test("is refused when it is shorter than its header or its declared length") {
            val data = reparseData(
                tag = ReparsePoints.SYMLINK_TAG,
                fixed = SYMLINK_FIXED,
                substitute = NT_TARGET,
                printed = TARGET,
            )

            ReparsePoints.target(data, length = HEADER - 1).errorOrNull() shouldBe FileError.Failed
            ReparsePoints.target(data, length = data.size - 1).errorOrNull() shouldBe FileError.Failed
            ReparsePoints.target(data, length = data.size + 1).errorOrNull() shouldBe FileError.Failed
        }

        test("is refused when its names lie outside it or have an odd length") {
            val outside = reparseData(
                tag = ReparsePoints.SYMLINK_TAG,
                fixed = SYMLINK_FIXED,
                substitute = NT_TARGET,
                printed = TARGET,
            )
            outside[HEADER + PRINT_OFFSET_FIELD] = Byte.MAX_VALUE
            outside[HEADER + SUBSTITUTE_LENGTH_FIELD] = Byte.MAX_VALUE
            val odd = reparseData(
                tag = ReparsePoints.SYMLINK_TAG,
                fixed = SYMLINK_FIXED,
                substitute = "",
                printed = TARGET,
            )
            odd[HEADER + PRINT_LENGTH_FIELD] = (odd[HEADER + PRINT_LENGTH_FIELD] + 1).toByte()

            ReparsePoints.target(outside, outside.size).errorOrNull() shouldBe FileError.Failed
            ReparsePoints.target(odd, odd.size).errorOrNull() shouldBe FileError.Failed
        }

        test("never throws, whatever the bytes") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_RANDOM), Arb.byte()), Arb.int(-1..MAX_RANDOM)) { bytes, length ->
                val result = ReparsePoints.target(bytes, length)

                (result is Raw.Ok || result is Raw.Failed) shouldBe true
            }
        }
    }
})

private fun reparseData(tag: Long, fixed: Int, substitute: String, printed: String): ByteArray {
    val substituteBytes = utf16(substitute)
    val printedBytes = utf16(printed)
    val body = ArrayList<Byte>()
    body += short(0)
    body += short(substituteBytes.size)
    body += short(substituteBytes.size)
    body += short(printedBytes.size)
    repeat(fixed - SYMLINK_FIXED + Int.SIZE_BYTES) { body += 0 }
    body += substituteBytes
    body += printedBytes
    val header = buildList {
        addAll(int32(tag))
        addAll(short(body.size))
        addAll(short(0))
    }
    return (header + body).toByteArray()
}

private fun utf16(text: String): List<Byte> = text.flatMap { char -> short(char.code) }

private fun short(value: Int): List<Byte> = listOf(value.toByte(), (value shr Byte.SIZE_BITS).toByte())

private fun int32(value: Long): List<Byte> = (0 until Int.SIZE_BYTES).map { index ->
    val shift = index * Byte.SIZE_BITS
    (value shr shift).toByte()
}
