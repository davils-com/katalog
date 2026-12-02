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

import com.davils.katalog.archive.fixture.bytes
import com.davils.katalog.archive.fixture.entry
import com.davils.katalog.archive.fixture.names
import com.davils.katalog.archive.fixture.open
import com.davils.katalog.archive.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.CRC32
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry as JdkZipEntry

private const val MAX_SAMPLE: Int = 50_000
private const val MANY: Int = 70_000
private const val CODE_PAGE: String = "IBM437"
private const val HIGH_HALF: Int = 128
private const val README: String = "docs/readme.txt"
private const val STORED: String = "stored.bin"

private fun written(block: ZipOutputStream.() -> Unit): ByteArray {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use(block)
    return output.toByteArray()
}

private fun ZipOutputStream.deflated(name: String, data: ByteArray) {
    putNextEntry(JdkZipEntry(name))
    write(data)
    closeEntry()
}

private fun ZipOutputStream.stored(name: String, data: ByteArray) {
    val entry = JdkZipEntry(name)
    val crc = CRC32()
    crc.update(data)
    entry.method = JdkZipEntry.STORED
    entry.size = data.size.toLong()
    entry.compressedSize = data.size.toLong()
    entry.crc = crc.value
    putNextEntry(entry)
    write(data)
    closeEntry()
}

class ZipOutputStreamTest : FunSpec({
    context("archives written by java.util.zip.ZipOutputStream") {
        test("read back with every entry, stored or deflated") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_SAMPLE), Arb.byte())) { data ->
                val archive = open(
                    written {
                        putNextEntry(JdkZipEntry("docs/"))
                        closeEntry()
                        deflated(README, data)
                        stored(STORED, data)
                        setComment("a comment")
                    },
                )

                archive.names() shouldContainExactly listOf("docs/", README, STORED)
                archive.bytes(archive.entry(README)) shouldBe data
                archive.bytes(archive.entry(STORED)) shouldBe data
            }
        }

        test("read names in UTF-8") {
            val name = "grüße/中文.txt"
            val archive = open(written { deflated(name, "hello".encodeToByteArray()) })

            archive.text(name) shouldBe "hello"
        }

        test("read an archive of more entries than fit the classic end record") {
            val archive = open(written { repeat(MANY) { index -> deflated("e$index", byteArrayOf(index.toByte())) } }) {
                maxEntries = MANY
            }

            archive.index.entries.size shouldBe MANY
            archive.bytes(archive.entry("e${MANY - 1}")) shouldBe byteArrayOf((MANY - 1).toByte())
        }
    }

    context("code page 437") {
        test("decodes every byte like the charset of the JDK") {
            val bytes = ByteArray(HIGH_HALF) { index -> (index + HIGH_HALF).toByte() }

            NameDecoding.decode(bytes, isUtf8 = false).text shouldBe String(bytes, Charset.forName(CODE_PAGE))
        }
    }
})
