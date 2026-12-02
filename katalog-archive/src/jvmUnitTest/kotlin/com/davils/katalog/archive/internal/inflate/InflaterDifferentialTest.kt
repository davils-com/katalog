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

package com.davils.katalog.archive.internal.inflate

import com.davils.katalog.archive.fixture.inflateAll
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater as JdkInflater

private const val MAX_SAMPLE: Int = 20_000
private const val MAX_GARBAGE: Int = 2_000
private const val BUFFER_SIZE: Int = 8_192
private const val ALPHABET: Int = 6
private const val MAX_LEVEL: Int = 9
private const val SMALL_CHUNK: Int = 97

private fun deflate(data: ByteArray, level: Int, strategy: Int): ByteArray {
    val deflater = Deflater(level, true)
    deflater.setStrategy(strategy)
    deflater.setInput(data)
    deflater.finish()
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_SIZE)
    while (!deflater.finished()) output.write(buffer, 0, deflater.deflate(buffer))
    deflater.end()
    return output.toByteArray()
}

private fun jdkInflate(stream: ByteArray): ByteArray? {
    val inflater = JdkInflater(true)
    inflater.setInput(stream)
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_SIZE)
    val result = runCatching {
        var isProgressing = true
        while (!inflater.finished() && isProgressing) {
            val count = inflater.inflate(buffer)
            output.write(buffer, 0, count)
            isProgressing = count > 0 || !inflater.needsInput()
        }
        output.toByteArray().takeIf { inflater.finished() }
    }
    inflater.end()
    return result.getOrNull()
}

class InflaterDifferentialTest : FunSpec({
    context("against java.util.zip") {
        test("inflates whatever the Deflater of the JDK writes, at every level and strategy") {
            val levels = Arb.int(0..MAX_LEVEL)
            val strategies = Arb.element(Deflater.DEFAULT_STRATEGY, Deflater.FILTERED, Deflater.HUFFMAN_ONLY)
            val skewed = Arb.byteArray(Arb.int(0..MAX_SAMPLE), Arb.byte(min = 0, max = ALPHABET.toByte()))
            checkAll(genA = skewed, genB = levels, genC = strategies) { data, level, strategy ->
                val stream = deflate(data = data, level = level, strategy = strategy)

                inflateAll(stream) shouldBe data
                inflateAll(stream, chunk = SMALL_CHUNK) shouldBe data
            }
        }

        test("inflates random data the same way") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_SAMPLE), Arb.byte())) { data ->
                val stream = deflate(
                    data = data,
                    level = Deflater.BEST_COMPRESSION,
                    strategy = Deflater.DEFAULT_STRATEGY,
                )

                inflateAll(stream) shouldBe data
            }
        }

        test("accepts no garbage that the JDK refuses and yields the same bytes for what both accept") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_GARBAGE), Arb.byte())) { garbage ->
                val ours = runCatching { inflateAll(garbage) }.getOrNull()
                val theirs = jdkInflate(garbage)

                ours?.let { inflated -> theirs shouldBe inflated }
            }
        }

        test("computes the CRC-32 of the JDK") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_SAMPLE), Arb.byte())) { data ->
                val ours = Crc32()
                ours.update(bytes = data, offset = 0, length = data.size)
                val theirs = CRC32()
                theirs.update(data)

                ours.value shouldBe theirs.value.toInt()
            }
        }
    }
})
