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

package com.davils.katalog.web.internal

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val VALUE: String = "value"
private const val USAGE: Long = 1_024
private const val QUOTA: Long = 4_096

class BrowserValuesTest : FunSpec({
    context("the text of a read of Web Storage") {
        test("decodes every status") {
            StorageRead.decoded("0$VALUE") shouldBe StorageRead.Found(VALUE)
            StorageRead.decoded("0") shouldBe StorageRead.Found("")
            StorageRead.decoded("1") shouldBe StorageRead.Absent
            StorageRead.decoded("2") shouldBe StorageRead.TooLong
            StorageRead.decoded("3SecurityError") shouldBe StorageRead.Failed(BrowserFailure.Security)
            StorageRead.decoded("3") shouldBe StorageRead.Failed(BrowserFailure.Failed)
        }

        test("is unavailable without a text and a failure with an unknown status") {
            StorageRead.decoded(null) shouldBe StorageRead.Failed(BrowserFailure.Unavailable)
            StorageRead.decoded("") shouldBe StorageRead.Failed(BrowserFailure.Unavailable)
            StorageRead.decoded("9") shouldBe StorageRead.Failed(BrowserFailure.Failed)
        }
    }

    context("the kind of an entry") {
        test("is read from the kind of its handle") {
            OpfsEntryKind.of("file") shouldBe OpfsEntryKind.File
            OpfsEntryKind.of("directory") shouldBe OpfsEntryKind.Directory
            OpfsEntryKind.of("symlink") shouldBe null
            OpfsEntryKind.of(null) shouldBe null
        }
    }

    context("the features of the browser") {
        test("are decoded bit by bit") {
            val bits = listOf(
                BrowserFeatures.WEB_STORAGE,
                BrowserFeatures.STORAGE_MANAGER,
                BrowserFeatures.DIRECTORY,
                BrowserFeatures.WRITABLE,
                BrowserFeatures.SYNC_ACCESS,
                BrowserFeatures.MOVE,
                BrowserFeatures.LOCKS,
                BrowserFeatures.BROADCAST,
                BrowserFeatures.OBSERVER,
            )
            val all = BrowserFeatures.decoded(bits.sum())

            bits.map { bit -> BrowserFeatures.decoded(bit) }.toSet().size shouldBe bits.size
            all shouldBe BrowserFeatures(
                hasWebStorage = true,
                hasStorageManager = true,
                hasDirectory = true,
                hasWritable = true,
                hasSyncAccess = true,
                hasMove = true,
                hasLocks = true,
                hasBroadcast = true,
                hasObserver = true,
            )
            all.hasFileSystem shouldBe true
        }

        test("need a directory and writable files for a file system") {
            BrowserFeatures.NONE.hasFileSystem shouldBe false
            BrowserFeatures.decoded(BrowserFeatures.DIRECTORY).hasFileSystem shouldBe false
        }
    }

    context("an estimate of the storage") {
        test("holds the usage and the quota") {
            val estimate = StorageEstimate(usage = USAGE, quota = QUOTA)

            estimate.usage shouldBe USAGE
            estimate.quota shouldBe QUOTA
        }
    }

    context("a result of the browser") {
        test("carries its value or its failure") {
            val ok: BrowserResult<String> = BrowserResult.Ok(VALUE)
            val failed: BrowserResult<String> = BrowserResult.Failed(BrowserFailure.Busy)

            ok.valueOrNull() shouldBe VALUE
            ok.failureOrNull() shouldBe null
            failed.valueOrNull() shouldBe null
            failed.failureOrNull() shouldBe BrowserFailure.Busy
            ok.then { value -> BrowserResult.Ok(value.length) } shouldBe BrowserResult.Ok(VALUE.length)
            failed.then { value -> BrowserResult.Ok(value.length) } shouldBe failed
        }
    }
})
