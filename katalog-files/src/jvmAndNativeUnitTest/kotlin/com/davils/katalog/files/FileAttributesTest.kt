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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.EPOCH_TIMES
import com.davils.katalog.files.internal.disk.attributesOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val KEY: String = "key"
private const val OWNER: String = "owner"
private const val GROUP: String = "group"

private val full: FileAttributes = FileAttributes(
    type = FileType.SymbolicLink,
    size = 1,
    times = EPOCH_TIMES,
    key = FileKey(KEY),
    permissions = setOf(PosixPermission.OwnerRead),
    owner = OWNER,
    group = GROUP,
    dosAttributes = setOf(DosAttribute.Hidden),
    linkCount = 1,
)

class FileAttributesTest : FunSpec({
    context("naming the type") {
        test("tells a link and an other entry apart") {
            full.isSymbolicLink shouldBe true
            full.isOther shouldBe false
            attributesOf(type = FileType.Other).isOther shouldBe true
            attributesOf().isSymbolicLink shouldBe false
        }

        test("keeps the times it was given") {
            full.creation shouldBe null
            full.lastAccess shouldBe EPOCH_TIMES.lastAccess
        }
    }

    context("comparing") {
        test("equals only attributes with the same values") {
            full shouldBe FileAttributes(
                type = FileType.SymbolicLink,
                size = 1,
                times = EPOCH_TIMES,
                key = FileKey(KEY),
                permissions = setOf(PosixPermission.OwnerRead),
                owner = OWNER,
                group = GROUP,
                dosAttributes = setOf(DosAttribute.Hidden),
                linkCount = 1,
            )
            full shouldNotBe attributesOf()
            full.equals(KEY) shouldBe false
        }
    }

    context("showing") {
        test("shows every value that is present") {
            val shown = full.toString()

            shown shouldContain "key=FileKey($KEY)"
            shown shouldContain "permissions=[OwnerRead]"
            shown shouldContain "dosAttributes=[Hidden]"
            shown shouldContain OWNER
            shown shouldContain GROUP
        }

        test("shows none for every value that is absent") {
            attributesOf().toString() shouldContain "key=none, permissions=none, owner=none, group=none"
        }
    }
})
