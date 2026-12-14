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

package com.davils.katalog.archive

import com.davils.katalog.archive.fixture.ScriptedSource
import com.davils.katalog.archive.fixture.zip
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ArchiveSource
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.testing.ProviderContract
import com.davils.katalog.testing.archive.ByteArchiveSource
import com.davils.katalog.testing.archive.ZipEntryBuilder
import com.davils.katalog.testing.archive.ZipProviderFixture
import com.davils.kore.core.size.DataSize
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Instant

private const val TEXT: String = "hello, archive"
private const val README: String = "readme.txt"
private const val PACKED: String = "packed.txt"
private const val OTHER: String = "other.txt"
private const val CHUNK: Int = 4
private const val PREFIX: Int = 9
private const val STAMP: Long = 1_700_000_000L
private const val SMALL_MEMORY: Long = 4L
private const val RANGE_END: Int = 4

private suspend fun providerOf(bytes: ByteArray, opener: ZipOpener = zipOpener()): ZipProvider {
    val opened = opener.open(ByteArchiveSource(ByteString(bytes), modifiedAt = Instant.fromEpochSeconds(STAMP)))
    return opened.shouldBeInstanceOf<ProviderResult.Success<ZipProvider>>().value
}

private fun sample(): ByteArray = zip {
    file(name = README, text = TEXT)
    entry(PACKED) {
        text = TEXT
        deflated()
    }
    entry("dir/")
    file(name = "implied/inner.txt", text = TEXT)
    entry("secret") { flags = ZipEntryBuilder.ENCRYPTED_FLAG }
}

private suspend fun ZipProvider.text(
    name: String,
    offset: Long = 0L,
    length: Long? = null,
): List<ProviderResult<ByteString>> =
    read(path = RelativePath.parse(name), offset = offset, length = length, chunkSize = CHUNK).toList()

private fun List<ProviderResult<ByteString>>.joined(): String =
    joinToString(separator = "") { result -> (result as ProviderResult.Success).value.decodeToString() }

private fun smallMemoryOpener(): ZipOpener = zipOpener(
    zipLimits {
        maxInMemorySize = DataSize(SMALL_MEMORY)
        maxEntrySize = DataSize(TEXT.length.toLong())
    },
)

private suspend fun opened(source: ArchiveSource): ZipProvider {
    val result = zipOpener().open(source)
    return result.shouldBeInstanceOf<ProviderResult.Success<ZipProvider>>().value
}

class ZipProviderTest : FunSpec({
    context("the provider contract") {
        listOf(ZipProviderFixture(), ZipProviderFixture(isDeflated = false)).forEach { fixture ->
            val contract = ProviderContract(fixture, capabilities = emptySet())
            contract.checks().forEach { check ->
                test("$fixture $check") { check.run() }
            }
        }
    }

    context("the opener") {
        test("declines what is no ZIP archive") {
            zipOpener().open(ByteArchiveSource(ByteString())) shouldBe null
            zipOpener().open(ByteArchiveSource("plain text that is no archive".encodeToByteString())) shouldBe null
        }

        test("refuses a broken ZIP archive as corrupt") {
            val broken = zip {
                entry(README) {
                    text = TEXT
                    centralSignature = 0
                }
            }

            zipOpener().open(ByteArchiveSource(ByteString(broken))) shouldBe ProviderResult.Failure(
                FileFailure.Corrupt("the ZIP archive is corrupt: invalid central directory"),
            )
        }

        test("refuses an archive spread over several disks as unsupported") {
            val spanned = zip {
                file(name = README, text = TEXT)
                endDisk = 1
            }

            zipOpener().open(ByteArchiveSource(ByteString(spanned))) shouldBe
                ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Read))
        }

        test("hands on a failure of its source") {
            val failure = FileFailure.Unavailable("gone")
            val source = ByteArchiveSource(ByteString(sample()), failure = failure)

            zipOpener().open(source) shouldBe ProviderResult.Failure(failure)
        }

        test("refuses a source that answers with more bytes than asked for") {
            val bytes = ByteString(sample())
            val source = object : ArchiveSource by ByteArchiveSource(bytes) {
                override fun read(offset: Long, length: Long): Flow<ProviderResult<ByteString>> =
                    flowOf(ProviderResult.Success(bytes))
            }

            zipOpener().open(source) shouldBe ProviderResult.Failure(
                FileFailure.Corrupt("the ZIP archive is corrupt: unexpected read length"),
            )
        }
    }

    context("an opened archive") {
        test("shows its skipped entries and the bytes in front of it") {
            val provider = providerOf(
                zip {
                    file(name = "../evil", text = TEXT)
                    file(name = README, text = TEXT)
                    prefix = ByteString(ByteArray(PREFIX))
                },
            )

            provider.skipped.map { skipped -> skipped.reason } shouldContainExactly
                listOf(UnsafeEntryReason.ParentReference)
            provider.prepended shouldBe PREFIX.toLong()
            provider.skippedEntries shouldBe 1
            provider.toString() shouldBe "ZipProvider(entries=1, skipped=1)"
        }

        test("reports explicit directories with their time and implied ones with the time of the archive") {
            val provider = providerOf(sample())
            val explicit = provider.attributes(RelativePath.parse("dir")) as ProviderResult.Success
            val implied = provider.attributes(RelativePath.parse("implied")) as ProviderResult.Success

            explicit.value.kind shouldBe FileKind.Directory
            explicit.value.modifiedAt shouldBe Instant.parse("2025-01-01T00:00:00Z")
            implied.value.modifiedAt shouldBe Instant.fromEpochSeconds(STAMP)
            implied.value.isReadOnly shouldBe true
        }
    }

    context("reads") {
        test("deliver whole entries in chunks, stored or deflated") {
            val provider = providerOf(sample())

            provider.text(README).joined() shouldBe TEXT
            provider.text(PACKED).joined() shouldBe TEXT
        }

        test("deliver parts of stored and deflated entries") {
            val provider = providerOf(sample())

            val stored = provider.text(README, offset = 1L, length = 3L)
            val first = provider.text(PACKED, offset = 0L, length = 1L)

            stored.joined() shouldBe TEXT.substring(startIndex = 1, endIndex = RANGE_END)
            provider.text(PACKED, offset = 2L).joined() shouldBe TEXT.substring(2)
            first.joined() shouldBe TEXT.substring(startIndex = 0, endIndex = 1)
            provider.text(README, offset = 1L, length = 0L) shouldBe emptyList()
        }

        test("hold only one deflated entry in memory and inflate another when it is asked for") {
            val provider = providerOf(
                zip {
                    entry(PACKED) {
                        text = TEXT
                        deflated()
                    }
                    entry(OTHER) {
                        text = TEXT.reversed()
                        deflated()
                    }
                },
            )

            provider.text(PACKED, offset = 1L).joined() shouldBe TEXT.substring(1)
            provider.text(OTHER, offset = 1L).joined() shouldBe TEXT.reversed().substring(1)
            provider.text(PACKED, offset = 1L).joined() shouldBe TEXT.substring(1)
        }

        test("refuse a part of a deflated entry larger than the memory allows") {
            val provider = providerOf(sample(), smallMemoryOpener())

            provider.text(PACKED, offset = 1L) shouldBe listOf(
                ProviderResult.Failure(
                    FileFailure.LimitExceeded(
                        FileLimit.FileSize,
                        actual = TEXT.length.toLong(),
                        allowed = SMALL_MEMORY,
                    ),
                ),
            )
        }

        test("refuse an entry larger than one read may be") {
            val provider = providerOf(zip { file(name = README, text = TEXT + TEXT) }, smallMemoryOpener())

            provider.text(README) shouldBe listOf(
                ProviderResult.Failure(
                    FileFailure.LimitExceeded(
                        FileLimit.FileSize,
                        actual = TEXT.length * 2L,
                        allowed = TEXT.length.toLong(),
                    ),
                ),
            )
        }

        test("end with a corrupt failure when the checksum does not match") {
            val provider = providerOf(
                zip {
                    entry(README) {
                        text = TEXT
                        crc = 1
                    }
                },
            )

            provider.text(README).last() shouldBe ProviderResult.Failure(
                FileFailure.Corrupt("the ZIP archive is corrupt: checksum mismatch"),
            )
        }

        test("fail for encrypted entries and directories") {
            val provider = providerOf(sample())

            val unsupported = ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Read))

            provider.text("secret") shouldBe listOf(unsupported)
            provider.text("dir") shouldBe listOf(
                ProviderResult.Failure(FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)),
            )
        }

        test("hand on a failure of the source while reading") {
            val failure = FileFailure.Unavailable("gone")
            val source = ScriptedSource(ByteArchiveSource(ByteString(sample()))) { ProviderResult.Failure(failure) }
            val provider = opened(source)
            source.healthyReads = source.reads

            provider.text(README) shouldBe listOf(ProviderResult.Failure(failure))
        }

        test("let an unexpected exception of the source pass") {
            val source = ScriptedSource(ByteArchiveSource(ByteString(sample()))) {
                throw IllegalStateException("broken source")
            }
            val provider = opened(source)
            source.healthyReads = source.reads

            shouldThrow<IllegalStateException> { provider.text(README) }
        }

        test("refuse a negative offset and a chunk size that is not positive") {
            val provider = providerOf(sample())

            shouldThrow<IllegalArgumentException> {
                provider.read(
                    path = RelativePath.parse(README),
                    offset = -1L,
                    length = null,
                    chunkSize = CHUNK,
                )
            }
            shouldThrow<IllegalArgumentException> {
                provider.read(
                    path = RelativePath.parse(README),
                    offset = 0L,
                    length = null,
                    chunkSize = 0,
                )
            }
        }
    }
})
