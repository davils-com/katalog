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

import com.davils.katalog.archive.fixture.corruption
import com.davils.katalog.archive.fixture.names
import com.davils.katalog.archive.fixture.open
import com.davils.katalog.archive.fixture.problemOf
import com.davils.katalog.archive.fixture.text
import com.davils.katalog.archive.fixture.zip
import com.davils.katalog.archive.internal.ArchiveProblem
import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.UnsupportedFeature
import com.davils.katalog.testing.archive.ZipEntryBuilder
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val README: String = "readme.txt"
private const val LONG_NAME: Int = 60
private const val CONTENT: String = "the content"
private const val OTHER: String = "other.txt"
private const val PREFIX_SIZE: Int = 37
private const val COMMENT_SIZE: Int = 300
private const val FOUR_BYTES: Int = 4
private const val CENTRAL_SIZE_LIE: Long = 1_000_000L
private const val ZIP64_EXTRA: Int = 1
private const val LONG_BYTES: Int = 8
private const val BAD_SIGNATURE: Int = 0x12345678
private const val EXTENSIBLE_SIZE: Int = 10
private const val MAX_U16: Int = 0xFFFF
private const val TIMESTAMP_EXTRA: Int = 0x5455
private const val TIMESTAMP_SECONDS: Int = 1_700_000_000
private const val TIMESTAMP_SIZE: Int = 5

private fun readme(): ByteArray = zip { file(name = README, text = CONTENT) }

private fun extra(id: Int, data: ByteArray): ByteArray =
    byteArrayOf(id.toByte(), (id ushr Byte.SIZE_BITS).toByte(), data.size.toByte(), 0) + data

private fun littleEndian(value: Long, width: Int): ByteArray =
    ByteArray(width) { index -> (value ushr index * Byte.SIZE_BITS).toByte() }

class ZipStructureTest : FunSpec({
    context("the end of central directory record") {
        test("is found behind an archive comment") {
            val archive = open(
                zip {
                    file(name = README, text = CONTENT)
                    comment = ByteString(ByteArray(COMMENT_SIZE) { 'c'.code.toByte() })
                },
            )

            archive.text(README) shouldBe CONTENT
        }

        test("is missing when the comment length does not reach the end of the archive") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                trailing = ByteString(byteArrayOf(0, 0))
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.MissingEndRecord)
        }

        test("is missing in an archive shorter than the record") {
            problemOf { open(ByteArray(EXTENSIBLE_SIZE)) } shouldBe corruption(Defect.MissingEndRecord)
            problemOf {
                open(
                    ByteArray(EXTENSIBLE_SIZE * EXTENSIBLE_SIZE),
                )
            } shouldBe corruption(Defect.MissingEndRecord)
        }

        test("reads an empty archive") {
            open(zip { }).index.entries shouldBe emptyList()
        }

        test("refuses an archive spread over several disks") {
            val spanned = zip {
                file(name = README, text = CONTENT)
                endDisk = 1
            }
            val split = zip {
                file(name = README, text = CONTENT)
                endEntriesOnDisk = 0
            }

            problemOf { open(spanned) } shouldBe ArchiveProblem.Unsupported(UnsupportedFeature.SpannedArchive)
            problemOf { open(split) } shouldBe ArchiveProblem.Unsupported(UnsupportedFeature.SpannedArchive)
        }

        test("refuses a central directory that starts before the archive") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                endCentralSize = CENTRAL_SIZE_LIE
            }
            val shifted = zip {
                file(name = README, text = CONTENT)
                endCentralOffset = Int.MAX_VALUE.toLong()
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.CentralDirectoryOutOfBounds)
            problemOf { open(shifted) } shouldBe corruption(Defect.CentralDirectoryOutOfBounds)
        }

        test("refuses a central directory too small for the entries it declares") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                endEntries = 2
                endEntriesOnDisk = 2
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidCentralDirectory)
        }
    }

    context("prepended data") {
        test("shifts every offset, as in a self-extracting archive") {
            val archive = open(
                zip {
                    file(name = README, text = CONTENT)
                    file(name = OTHER, text = CONTENT + CONTENT)
                    prefix = ByteString(ByteArray(PREFIX_SIZE) { 'x'.code.toByte() })
                },
            )

            archive.index.prepended shouldBe PREFIX_SIZE.toLong()
            archive.text(OTHER) shouldBe CONTENT + CONTENT
        }

        test("is reported as zero for a plain archive") {
            open(readme()).index.prepended shouldBe 0L
        }
    }

    context("Zip64") {
        test("reads entries whose sizes and offsets live in Zip64 extra fields") {
            val archive = open(
                zip {
                    entry(README) {
                        text = CONTENT
                        isZip64 = true
                    }
                    entry(OTHER) {
                        text = CONTENT
                        isZip64 = true
                        deflated()
                    }
                    isZip64End = true
                },
            )

            archive.text(README) shouldBe CONTENT
            archive.text(OTHER) shouldBe CONTENT
        }

        test("finds the Zip64 record at its declared offset when it carries extensible data") {
            val archive = open(
                zip {
                    file(name = README, text = CONTENT)
                    isZip64End = true
                    zip64Extensible = ByteString(ByteArray(EXTENSIBLE_SIZE))
                },
            )

            archive.text(README) shouldBe CONTENT
        }

        test("finds the Zip64 record of a self-extracting archive in front of its locator") {
            val archive = open(
                zip {
                    file(name = README, text = CONTENT)
                    isZip64End = true
                    prefix = ByteString(ByteArray(PREFIX_SIZE))
                },
            )

            archive.index.prepended shouldBe PREFIX_SIZE.toLong()
        }

        test("refuses a Zip64 record that is nowhere to be found") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                zip64Extensible = ByteString(ByteArray(EXTENSIBLE_SIZE))
                zip64RecordOffset = 1L
            }
            val beyond = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                zip64Extensible = ByteString(ByteArray(EXTENSIBLE_SIZE))
                zip64RecordOffset = Long.MAX_VALUE
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidZip64)
            problemOf { open(beyond) } shouldBe corruption(Defect.InvalidZip64)
        }

        test("ignores a negative offset of the Zip64 record") {
            val archive = open(
                zip {
                    file(name = README, text = CONTENT)
                    isZip64End = true
                    zip64RecordOffset = -1L
                },
            )

            archive.text(README) shouldBe CONTENT
        }

        test("refuses a Zip64 record whose size does not end at the locator") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                zip64RecordSize = 1L
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidZip64)
        }

        test("refuses Zip64 values beyond the range of a signed number") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                zip64CentralOffset = -1L
            }
            val entries = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                zip64Entries = -1L
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidZip64)
            problemOf { open(entries) } shouldBe corruption(Defect.InvalidZip64)
        }

        test("refuses a Zip64 archive spread over several disks") {
            val disks = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                locatorDisks = 2
            }
            val recordDisk = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                locatorDisk = 1
            }
            val directoryDisk = zip {
                file(name = README, text = CONTENT)
                isZip64End = true
                zip64Disk = 1L
            }

            problemOf { open(disks) } shouldBe ArchiveProblem.Unsupported(UnsupportedFeature.SpannedArchive)
            problemOf { open(recordDisk) } shouldBe ArchiveProblem.Unsupported(UnsupportedFeature.SpannedArchive)
            problemOf { open(directoryDisk) } shouldBe ArchiveProblem.Unsupported(UnsupportedFeature.SpannedArchive)
        }

        test("takes the count of the record literally without a locator") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                endEntries = MAX_U16
                endEntriesOnDisk = MAX_U16
            }
            val atStart = zip {
                endEntries = MAX_U16
                endEntriesOnDisk = MAX_U16
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidCentralDirectory)
            problemOf { open(atStart) } shouldBe corruption(Defect.InvalidCentralDirectory)
        }

        test("refuses an entry that announces a Zip64 field without the extra field") {
            val bytes = zip {
                entry(README) {
                    text = CONTENT
                    size = 0xFFFF_FFFFL
                }
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidZip64)
        }

        test("refuses a Zip64 extra field of a negative size and a second Zip64 extra field") {
            val negative = zip {
                entry(README) {
                    text = CONTENT
                    size = 0xFFFF_FFFFL
                    centralExtra = ByteString(extra(ZIP64_EXTRA, littleEndian(value = -1L, width = LONG_BYTES)))
                }
            }
            val twice = zip {
                entry(README) {
                    text = CONTENT
                    centralExtra = ByteString(extra(ZIP64_EXTRA, ByteArray(0)) + extra(ZIP64_EXTRA, ByteArray(0)))
                }
            }

            problemOf { open(negative) } shouldBe corruption(Defect.InvalidZip64)
            problemOf { open(twice) } shouldBe corruption(Defect.InvalidZip64)
        }

        test("reads the disk of an entry from its Zip64 extra field") {
            val bytes = zip {
                entry(README) {
                    text = CONTENT
                    disk = MAX_U16
                    centralExtra = ByteString(extra(ZIP64_EXTRA, littleEndian(value = 1L, width = FOUR_BYTES)))
                }
            }
            val zero = zip {
                entry(README) {
                    text = CONTENT
                    disk = MAX_U16
                    centralExtra = ByteString(extra(ZIP64_EXTRA, littleEndian(value = 0L, width = FOUR_BYTES)))
                }
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidCentralDirectory)
            open(zero).text(README) shouldBe CONTENT
        }
    }

    context("the central directory") {
        test("refuses a record without its signature") {
            val bytes = zip {
                entry(README) {
                    text = CONTENT
                    centralSignature = BAD_SIGNATURE
                }
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidCentralDirectory)
        }

        test("refuses bytes behind the last record") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                centralPadding = ByteString(ByteArray(FOUR_BYTES))
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidCentralDirectory)
        }

        test("refuses a directory that ends before the records it declares") {
            val bytes = zip {
                file(name = "n".repeat(LONG_NAME), text = CONTENT)
                endEntries = 2
                endEntriesOnDisk = 2
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidCentralDirectory)
        }

        test("refuses fewer records than declared") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                centralPadding = ByteString(ByteArray(FOUR_BYTES * 12))
                endEntries = 2
                endEntriesOnDisk = 2
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidCentralDirectory)
        }

        test("refuses an extra field that runs past its record") {
            val bytes = zip {
                entry(README) {
                    text = CONTENT
                    centralExtra = ByteString(byteArrayOf(1, 0, FOUR_BYTES.toByte()))
                }
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.InvalidExtraField)
        }

        test("takes the time of an extended timestamp over the time of DOS") {
            val timestamp = byteArrayOf(1) + littleEndian(value = TIMESTAMP_SECONDS.toLong(), width = FOUR_BYTES)
            val archive = open(
                zip {
                    entry(README) {
                        text = CONTENT
                        centralExtra = ByteString(extra(TIMESTAMP_EXTRA, timestamp))
                    }
                    entry(OTHER) {
                        text = CONTENT
                        centralExtra = ByteString(
                            extra(TIMESTAMP_EXTRA, byteArrayOf(0)) + extra(TIMESTAMP_EXTRA, ByteArray(TIMESTAMP_SIZE)),
                        )
                    }
                },
            )

            archive.index.entries.map(ZipEntry::modifiedEpochSeconds) shouldContainExactly
                listOf(TIMESTAMP_SECONDS.toLong(), dosEpochSeconds(time = 0, date = ZipEntryBuilder.DEFAULT_DATE))
        }
    }

    context("the local headers") {
        test("must carry their signature") {
            val bytes = zip {
                entry(README) {
                    text = CONTENT
                    localSignature = BAD_SIGNATURE
                }
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.LocalHeaderMismatch)
        }

        test("must repeat the name, the method and the flags of the central directory") {
            val name = zip {
                entry(README) {
                    text = CONTENT
                    localName = ByteString("evil.txt.".encodeToByteArray())
                }
            }
            val method = zip {
                entry(README) {
                    text = CONTENT
                    localMethod = ZipEntryBuilder.DEFLATED
                }
            }
            val flags = zip {
                entry(README) {
                    text = CONTENT
                    localFlags = ZipEntryBuilder.UTF8_FLAG
                }
            }

            problemOf { open(name) } shouldBe corruption(Defect.LocalHeaderMismatch)
            problemOf { open(method) } shouldBe corruption(Defect.LocalHeaderMismatch)
            problemOf { open(flags) } shouldBe corruption(Defect.LocalHeaderMismatch)
        }

        test("must repeat the checksum and the sizes without a data descriptor") {
            val crc = zip {
                entry(README) {
                    text = CONTENT
                    localCrc = 1
                }
            }
            val size = zip {
                entry(README) {
                    text = CONTENT
                    localSize = 1L
                }
            }
            val compressed = zip {
                entry(README) {
                    text = CONTENT
                    localCompressedSize = 1L
                }
            }
            val wide = zip {
                entry(README) {
                    text = CONTENT
                    isZip64 = true
                    localSize = 1L
                }
            }

            problemOf { open(crc) } shouldBe corruption(Defect.LocalHeaderMismatch)
            problemOf { open(size) } shouldBe corruption(Defect.LocalHeaderMismatch)
            problemOf { open(compressed) } shouldBe corruption(Defect.LocalHeaderMismatch)
            problemOf { open(wide) } shouldBe corruption(Defect.LocalHeaderMismatch)
        }

        test("may leave the checksum and the sizes to a data descriptor") {
            val archive = open(
                zip {
                    entry(README) {
                        text = CONTENT
                        hasDescriptor = true
                        deflated()
                    }
                },
            )

            archive.text(README) shouldBe CONTENT
        }

        test("must lie in front of the central directory") {
            val header = zip {
                entry(README) {
                    text = CONTENT
                    headerOffset = Int.MAX_VALUE.toLong()
                }
            }
            val name = zip {
                entry(README) {
                    text = CONTENT
                    headerOffset = (CONTENT.length + README.length).toLong()
                }
            }
            val data = zip {
                entry(README) {
                    text = CONTENT
                    compressedSize = Int.MAX_VALUE.toLong()
                    localCompressedSize = Int.MAX_VALUE.toLong()
                }
            }

            problemOf { open(header) } shouldBe corruption(Defect.EntryOutOfBounds)
            problemOf { open(name) } shouldBe corruption(Defect.EntryOutOfBounds)
            problemOf { open(data) } shouldBe corruption(Defect.EntryOutOfBounds)
        }

        test("must not overlap") {
            val bytes = zip {
                file(name = README, text = CONTENT)
                entry(OTHER) {
                    text = CONTENT
                    rawName = ByteString(README.encodeToByteArray())
                    headerOffset = 0L
                }
            }

            problemOf { open(bytes) } shouldBe corruption(Defect.OverlappingEntries)
        }
    }

    context("an archive of several entries") {
        test("keeps the entries in the order of the central directory") {
            val archive = open(
                zip {
                    file(name = OTHER, text = CONTENT)
                    file(name = README, text = CONTENT)
                    entry("dir/")
                },
            )

            archive.names() shouldContainExactly listOf(OTHER, README, "dir/")
            archive.index.entries.map(ZipEntry::position) shouldContainExactly listOf(0, 1, 2)
        }
    }
})
