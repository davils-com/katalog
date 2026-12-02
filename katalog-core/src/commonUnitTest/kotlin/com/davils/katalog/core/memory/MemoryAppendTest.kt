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

package com.davils.katalog.core.memory

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.getOrNull
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.io.bytestring.encodeToByteString

private const val LOG: String = "logs/app.log"
private const val SMALL: Long = 4L
private const val AGAIN: Long = 5L
private val PATH: RelativePath = RelativePath.parse(LOG)
private val DONE: ProviderResult<Unit> = ProviderResult.Success(Unit)

private suspend fun MemoryProvider.channel(): AppendChannel = checkNotNull(openAppend(PATH).getOrNull())

class MemoryAppendTest : FunSpec({
    context("an append channel of the memory provider") {
        test("creates the file again when it went away") {
            val provider = memoryProvider()
            val channel = provider.channel()
            provider.delete(PATH)
            channel.append("again".encodeToByteString()) shouldBe DONE
            provider.textOf(LOG) shouldBe "again"
            channel.size shouldBe AGAIN
            channel.toString() shouldContain "MemoryAppendChannel(size=5"
        }

        test("refuses a directory where its file was") {
            val provider = memoryProvider()
            val channel = provider.channel()
            provider.delete(PATH)
            provider.createDirectory(PATH)
            val wrongKind = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
            channel.append("x".encodeToByteString()) shouldBe ProviderResult.Failure(wrongKind)
        }

        test("keeps the bounds of the provider") {
            val provider = memoryProvider {
                maxFileSize = SMALL
                maxTotalBytes = SMALL + 1L
            }
            provider.put(path = "other", text = "ab")
            val channel = provider.channel()
            val tooLarge = ProviderResult.Failure(
                FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = AGAIN, allowed = SMALL),
            )
            channel.append("12345".encodeToByteString()) shouldBe tooLarge
            channel.append("123".encodeToByteString()) shouldBe DONE
            val full = ProviderResult.Failure(FileFailure.Unavailable("the memory provider is full"))
            channel.append("4".encodeToByteString()) shouldBe full
            provider.delete(PATH)
            channel.append("12345".encodeToByteString()) shouldBe tooLarge
        }
    }
})
