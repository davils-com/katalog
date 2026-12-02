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

package com.davils.katalog.testing.archive

import com.davils.katalog.archive.UnsafeEntryReason
import com.davils.katalog.archive.zipLimits
import com.davils.katalog.archive.zipOpener
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.testing.ContractViolation
import com.davils.katalog.testing.ProviderContract
import com.davils.katalog.testing.ProviderSeed
import com.davils.kore.core.size.DataSize
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val NAME: String = "a.txt"
private const val TEXT: String = "some text of the archive"
private const val PREFIX: Int = 5
private const val EXTENSIBLE: Int = 6
private const val MAX_U16: Int = 0xFFFF
private const val BAD_CRC: Int = 7
private const val TIME: Int = 0x6000
private const val OUT_OF_BOUNDS: String = "entry out of bounds"
private const val CENTRAL_INVALID: String = "invalid central directory"
private const val LOCAL_MISMATCH: String = "local header mismatch"

private fun corrupt(reason: String): FileFailure = FileFailure.Corrupt("the ZIP archive is corrupt: $reason")

class ZipArchiveTest : FunSpec({
    context("a valid archive") {
        test("is written with stored, deflated, Zip64 and described entries behind a prefix and a comment") {
            val archive = zipArchive {
                prefix = ByteString(ByteArray(PREFIX))
                comment = "comment".encodeToByteString()
                isZip64End = true
                file(name = NAME, text = TEXT)
                entry("deflated.txt") {
                    text = TEXT
                    deflated()
                    time = TIME
                }
                entry("wide.txt") {
                    text = TEXT
                    isZip64 = true
                    hasDescriptor = true
                    utf8()
                }
                entry("dir/")
            }
            val provider = providerOf(archive)

            provider.prepended shouldBe PREFIX.toLong()
            provider.content(NAME) shouldBe TEXT.encodeToByteString()
            provider.content("deflated.txt") shouldBe TEXT.encodeToByteString()
            provider.content("wide.txt") shouldBe TEXT.encodeToByteString()
        }

        test("is written with extensible data in its Zip64 record") {
            val archive = zipArchive {
                isZip64End = true
                zip64Extensible = ByteString(ByteArray(EXTENSIBLE))
                file(name = NAME, text = TEXT)
            }

            providerOf(archive).content(NAME) shouldBe TEXT.encodeToByteString()
        }

        test("reads its entries back through the text of an entry") {
            val entry = ZipEntryBuilder(NAME)
            entry.text = TEXT

            entry.text shouldBe TEXT
            entry.rawName shouldBe NAME.encodeToByteString()
        }
    }

    context("a lying archive") {
        test("lies in its local headers") {
            val archive = zipArchive {
                entry("name") { localName = "other".encodeToByteString() }
                entry("method") { localMethod = ZipEntryBuilder.DEFLATED }
                entry("flags") { localFlags = ZipEntryBuilder.UTF8_FLAG }
                entry("crc") { localCrc = BAD_CRC }
                entry("size") { localSize = 1L }
                entry("compressed") { localCompressedSize = 1L }
            }

            failureOf(openedOf(archive)) shouldBe corrupt(LOCAL_MISMATCH)
        }

        test("lies in a Zip64 local header and in its signatures") {
            val wide = zipArchive {
                entry(NAME) {
                    text = TEXT
                    isZip64 = true
                    localSize = 1L
                    localCompressedSize = 1L
                }
            }
            val local = zipArchive { entry(NAME) { localSignature = 0 } }

            failureOf(openedOf(wide)) shouldBe corrupt(LOCAL_MISMATCH)
            failureOf(openedOf(local)) shouldBe corrupt(LOCAL_MISMATCH)
        }

        test("lies in its central directory") {
            val signature = zipArchive { entry(NAME) { centralSignature = 0 } }
            val padded = zipArchive {
                file(name = NAME, text = TEXT)
                centralPadding = ByteString(ByteArray(PREFIX))
            }
            val counted = zipArchive {
                file(name = NAME, text = TEXT)
                endEntries = MAX_U16
            }

            failureOf(openedOf(signature)) shouldBe corrupt(CENTRAL_INVALID)
            failureOf(openedOf(padded)) shouldBe corrupt(CENTRAL_INVALID)
            failureOf(openedOf(counted)) shouldBe corrupt(CENTRAL_INVALID)
        }

        test("lies in the sizes, the offset and the extra field of an entry") {
            val sized = zipArchive {
                entry(NAME) {
                    text = TEXT
                    size = Int.MAX_VALUE.toLong()
                    compressedSize = Int.MAX_VALUE.toLong()
                    localSize = Int.MAX_VALUE.toLong()
                    localCompressedSize = Int.MAX_VALUE.toLong()
                }
            }
            val shifted = zipArchive { entry(NAME) { headerOffset = Int.MAX_VALUE.toLong() } }
            val extra = zipArchive {
                entry(NAME) {
                    centralExtra = ByteString(byteArrayOf(1))
                    localExtra = ByteString(byteArrayOf(1))
                    disk = 1
                }
            }

            failureOf(openedOf(sized)) shouldBe corrupt(OUT_OF_BOUNDS)
            failureOf(openedOf(shifted)) shouldBe corrupt(OUT_OF_BOUNDS)
            failureOf(openedOf(extra)) shouldBe corrupt("invalid extra field")
        }

        test("lies in its end records") {
            val comment = zipArchive {
                file(name = NAME, text = TEXT)
                endCommentLength = 1
                trailing = ByteString(byteArrayOf(0, 0))
            }
            val central = zipArchive {
                file(name = NAME, text = TEXT)
                endCentralSize = Int.MAX_VALUE.toLong()
                endCentralOffset = 1L
                endEntriesOnDisk = 1
            }
            val record = zipArchive {
                file(name = NAME, text = TEXT)
                isZip64End = true
                zip64RecordOffset = 0L
                zip64RecordSize = 1L
                zip64Entries = 1L
                zip64CentralOffset = 0L
                zip64Disk = 0L
                locatorDisk = 0
                locatorDisks = 1
                endDisk = 0
            }

            openedOf(comment) shouldBe null
            failureOf(openedOf(central)).shouldBeInstanceOf<FileFailure.LimitExceeded>()
            failureOf(openedOf(record)) shouldBe corrupt("invalid zip64")
        }

        test("carries wrong checksums, payloads of its own and encrypted entries") {
            val provider = providerOf(
                zipArchive {
                    entry(NAME) {
                        text = TEXT
                        crc = BAD_CRC
                    }
                    entry("payload") {
                        method = ZipEntryBuilder.DEFLATED
                        data = TEXT.encodeToByteString()
                        payload = DeflateStreams.stored(TEXT.encodeToByteString())
                    }
                    entry("secret") {
                        flags = ZipEntryBuilder.ENCRYPTED_FLAG
                        method = ZipEntryBuilder.STORED
                        date = ZipEntryBuilder.DEFAULT_DATE
                    }
                    entry("../slip") { rawName = "../slip".encodeToByteString() }
                },
            )

            provider.failureOf(NAME) shouldBe corrupt("checksum mismatch")
            provider.content("payload") shouldBe TEXT.encodeToByteString()
            provider.failureOf("secret") shouldBe FileFailure.Unsupported(FileOperation.Read)
            provider.skipped.single().reason shouldBe UnsafeEntryReason.ParentReference
        }
    }

    context("the deflate streams") {
        test("compress long runs, every literal and empty data") {
            val bytes = ByteArray(Short.MAX_VALUE * 3) { index -> (index / Short.MAX_VALUE * 100).toByte() } +
                ByteArray(UByte.MAX_VALUE.toInt() + 1) { index -> index.toByte() }
            val provider = providerOf(
                zipArchive {
                    entry("runs") {
                        data = ByteString(bytes)
                        deflated()
                    }
                    entry("stored") {
                        method = ZipEntryBuilder.DEFLATED
                        data = ByteString(bytes)
                        payload = DeflateStreams.stored(ByteString(bytes))
                    }
                    entry("tail") {
                        text = "a run at the end: zzzzzz"
                        deflated()
                    }
                    entry("empty") {
                        method = ZipEntryBuilder.DEFLATED
                        payload = DeflateStreams.stored(ByteString())
                    }
                    entry("cut") {
                        data = TEXT.encodeToByteString()
                        method = ZipEntryBuilder.DEFLATED
                        payload = DeflateStreams.fixed(TEXT.encodeToByteString(), isLast = false)
                    }
                },
            )

            provider.content("runs") shouldBe ByteString(bytes)
            provider.content("stored") shouldBe ByteString(bytes)
            provider.content("empty") shouldBe ByteString()
            provider.failureOf("cut") shouldBe corrupt("truncated data")
        }
    }

    context("the fixture of the contract") {
        test("passes the read-only contract stored and deflated") {
            listOf(ZipProviderFixture(), ZipProviderFixture(isDeflated = false)).forEach { fixture ->
                val contract = ProviderContract(fixture, capabilities = emptySet())
                contract.checks().forEach { check -> check.run() }
                fixture.toString() shouldBe "ZipProviderFixture(isDeflated=${fixture.isDeflated})"
            }
        }

        test("fails when the opener refuses the archive of the seed") {
            val opener = zipOpener(zipLimits { maxCentralDirectorySize = DataSize(1L) })

            shouldThrow<ContractViolation> { ZipProviderFixture(opener).provider(ProviderSeed.STANDARD) }
        }
    }
})
