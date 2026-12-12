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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val OWNER_ONLY_MODE: Int = 0x180
private const val ALL_MODE: Int = 0x1FF
private const val OWNER_ONLY: String = "rw-------"
private const val OWNER_AND_GROUP_READ: Int = 0x1A0

class PermissionsTest : FunSpec({
    context("making permissions") {
        test("reads nine letters, a mode and a block alike") {
            val fromText = permissions("rw-r-----")
            val fromBlock = permissions {
                owner(read, write)
                group(read)
            }

            fromText shouldBe fromBlock
            fromText.mode shouldBe OWNER_AND_GROUP_READ
            permissions(OWNER_ONLY_MODE).toString() shouldBe OWNER_ONLY
            permissions(ALL_MODE).toString() shouldBe "rwxrwxrwx"
            permissions(0).toString() shouldBe "---------"
            permissions { others(execute) }.toString() shouldBe "--------x"
        }

        test("names the rights of every class") {
            val found = permissions("rwxr-x--x")

            found.owner shouldBe setOf(Right.Read, Right.Write, Right.Execute)
            found.group shouldBe setOf(Right.Read, Right.Execute)
            found.others shouldBe setOf(Right.Execute)
            permissions(0).owner shouldBe emptySet()
        }

        test("refuses a text that is not nine letters in place and a mode outside 0 to 0777") {
            listOf("rw-", "rw-r-----x", "wr-------", "rw-r----?").forEach { text ->
                shouldThrow<IllegalArgumentException> { permissions(text) }
            }
            shouldThrow<IllegalArgumentException> { permissions(-1) }
            shouldThrow<IllegalArgumentException> { permissions(ALL_MODE + 1) }
        }
    }

    context("comparing") {
        test("equals only permissions of the same mode") {
            permissions(OWNER_ONLY) shouldBe permissions(OWNER_ONLY_MODE)
            permissions(OWNER_ONLY).hashCode() shouldBe OWNER_ONLY_MODE
            permissions(OWNER_ONLY) shouldNotBe permissions("r--------")
            permissions(OWNER_ONLY).equals(OWNER_ONLY) shouldBe false
        }
    }

    context("converting") {
        test("round trips the permissions of POSIX") {
            val found = permissions("rwxr-x---")

            Permissions.of(found.posix) shouldBe found
            found.posix shouldBe PosixPermission.of(found.mode)
        }
    }
})
