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

import com.davils.katalog.archive.fixture.DeflateFixture
import com.davils.katalog.archive.fixture.TestLimits
import com.davils.katalog.archive.fixture.bytes
import com.davils.katalog.archive.fixture.corruption
import com.davils.katalog.archive.fixture.entry
import com.davils.katalog.archive.fixture.open
import com.davils.katalog.archive.fixture.problemOf
import com.davils.katalog.archive.fixture.text
import com.davils.katalog.archive.fixture.zip
import com.davils.katalog.archive.internal.ArchiveLimit
import com.davils.katalog.archive.internal.ArchiveProblem
import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.UnsupportedFeature
import com.davils.katalog.archive.internal.archiveOutcome
import com.davils.katalog.testing.archive.ZipEntryBuilder
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.io.bytestring.ByteString

private const val NAME: String = "data.bin"
private const val TEXT: String = "a text that is long enough to be worth a match: aaaaaaaaaaaaaaaaaaaaaaaa"
private const val LARGE: Int = 200_000
private const val MAX_SAMPLE: Int = 5_000
private const val BZIP2: Int = 12

class EntryReadTest : FunSpec({
    context("stored and deflated entries") {
        test("read back exactly what was written") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_SAMPLE), Arb.byte())) { data ->
                val archive = open(
                    zip {
                        entry(NAME) { this.data = ByteString(data) }
                        entry("deflated") {
                            this.data = ByteString(data)
                            deflated()
                        }
                    },
                )

                archive.bytes(archive.entry(NAME)) shouldBe data
                archive.bytes(archive.entry("deflated")) shouldBe data
            }
        }

        test("stream large entries in chunks") {
            val data = ByteArray(LARGE) { index -> (index % Byte.MAX_VALUE).toByte() }
            val archive = open(
                zip {
                    entry(NAME) { this.data = ByteString(data) }
                    entry("zeros") {
                        this.data = ByteString(ByteArray(LARGE))
                        deflated()
                    }
                },
            )

            archive.bytes(archive.entry(NAME)) shouldBe data
            archive.bytes(archive.entry("zeros")) shouldBe ByteArray(LARGE)
        }

        test("end with null and stay ended") {
            val archive = open(zip { entry(NAME) { text = TEXT } })
            val stream = archive.stream(archive.entry(NAME))

            stream.read()?.size shouldBe TEXT.length
            stream.read() shouldBe null
            stream.read() shouldBe null
        }

        test("read a stored entry whole") {
            val archive = open(zip { entry(NAME) { text = TEXT } })

            val read = archive.readAll(archive.entry(NAME), ArchiveLimit.EntrySize, allowed = Long.MAX_VALUE)

            read.toByteArray().decodeToString() shouldBe TEXT
        }
    }

    context("integrity") {
        test("refuses an entry whose checksum does not match its data") {
            val archive = open(
                zip {
                    entry(NAME) {
                        text = TEXT
                        crc = 1
                    }
                },
            )

            problemOf { archive.text(NAME) } shouldBe corruption(Defect.ChecksumMismatch)
        }

        test("refuses a deflated entry that inflates to more or less than it declares") {
            val archive = open(
                zip {
                    entry("more") {
                        text = TEXT
                        deflated()
                        hasDescriptor = true
                        size = TEXT.length - 1L
                    }
                    entry("less") {
                        text = TEXT
                        deflated()
                        hasDescriptor = true
                        size = TEXT.length + 1L
                    }
                },
            )

            problemOf { archive.text("more") } shouldBe corruption(Defect.SizeMismatch)
            problemOf { archive.text("less") } shouldBe corruption(Defect.SizeMismatch)
        }

        test("refuses a stored entry whose sizes differ") {
            val archive = open(
                zip {
                    entry(NAME) {
                        text = TEXT
                        hasDescriptor = true
                        size = TEXT.length + 1L
                    }
                },
            )

            problemOf { archive.stream(archive.entry(NAME)) } shouldBe corruption(Defect.SizeMismatch)
        }

        test("refuses compressed data behind the end of the deflate stream") {
            val archive = open(
                zip {
                    entry(NAME) {
                        text = TEXT
                        method = ZipEntryBuilder.DEFLATED
                        payload = ByteString(DeflateFixture.fixed(TEXT.encodeToByteArray()) + byteArrayOf(0))
                    }
                },
            )

            problemOf { archive.text(NAME) } shouldBe corruption(Defect.TrailingData)
        }

        test("refuses a deflate stream that ends too early") {
            val stream = DeflateFixture.fixed(TEXT.encodeToByteArray(), isLast = false)
            val archive = open(
                zip {
                    entry(NAME) {
                        text = TEXT
                        method = ZipEntryBuilder.DEFLATED
                        payload = ByteString(stream)
                    }
                },
            )

            problemOf { archive.text(NAME) } shouldBe corruption(Defect.TruncatedData)
        }

        test("refuses a source that answers with fewer bytes than asked for") {
            val bytes = zip { entry(NAME) { text = TEXT } }
            val source = RangedSource { _, _ -> ByteString() }

            problemOf { ZipArchive.open(source, bytes.size.toLong(), TestLimits.DEFAULT) } shouldBe
                corruption(Defect.UnexpectedReadLength)
        }
    }

    context("unsupported entries") {
        test("are listed but refused when read") {
            val archive = open(
                zip {
                    entry("secret") {
                        text = TEXT
                        flags = ZipEntryBuilder.ENCRYPTED_FLAG
                    }
                    entry("bzip2") {
                        text = TEXT
                        method = BZIP2
                        payload = ByteString(TEXT.encodeToByteArray())
                    }
                },
            )

            problemOf { archive.stream(archive.entry("secret")) } shouldBe
                ArchiveProblem.Unsupported(UnsupportedFeature.Encryption)
            problemOf { archive.stream(archive.entry("bzip2")) } shouldBe
                ArchiveProblem.Unsupported(UnsupportedFeature.CompressionMethod)
        }
    }

    context("outcomes") {
        test("turn a problem of the archive into a failure and a value into a success") {
            val failure = archiveOutcome { open(ByteArray(0)) }
            val success = archiveOutcome { open(zip { }) }

            failure.shouldBeInstanceOf<Outcome.Failure<ArchiveProblem>>().failure shouldBe
                corruption(Defect.MissingEndRecord)
            success.shouldBeInstanceOf<Outcome.Success<ZipArchive>>()
        }
    }
})
