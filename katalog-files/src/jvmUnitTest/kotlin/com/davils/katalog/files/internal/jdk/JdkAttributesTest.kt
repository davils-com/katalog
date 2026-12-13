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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import com.davils.katalog.files.PosixPermission
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.attribute.PosixFilePermission

private const val KEY: String = "(dev=1,ino=2)"
private const val OWNER: String = "ada"
private const val GROUP: String = "staff"

class JdkAttributesTest : FunSpec({
    context("reading the attributes of DOS") {
        test("takes every attribute that is set") {
            val attributes = JdkAttributes.of(DosFacts(isSet = true))

            attributes.dosAttributes shouldBe DosAttribute.entries.toSet()
            attributes.type shouldBe FileType.Other
            attributes.key shouldBe null
            attributes.permissions shouldBe null
            attributes.owner shouldBe null
        }

        test("takes no attribute that is cleared") {
            JdkAttributes.of(DosFacts(isSet = false)).dosAttributes shouldBe emptySet()
        }
    }

    context("reading the attributes of POSIX") {
        test("leaves out an owner and a group the system does not name") {
            val attributes = JdkAttributes.of(PosixFacts())

            attributes.owner shouldBe null
            attributes.group shouldBe null
            attributes.permissions shouldBe setOf(PosixPermission.OwnerRead)
            attributes.dosAttributes shouldBe null
            attributes.type shouldBe FileType.RegularFile
        }

        test("takes the key, the owner and the group the system names") {
            val attributes = JdkAttributes.of(PosixFacts(key = KEY, owner = OWNER, group = GROUP))

            attributes.key shouldBe FileKey(KEY)
            attributes.owner shouldBe OWNER
            attributes.group shouldBe GROUP
        }
    }

    context("handing permissions to a new entry") {
        test("hands over the permissions it is given and nothing without them") {
            val [attribute] = JdkAttributes.attributeOf(setOf(PosixPermission.OwnerRead)).toList()

            attribute.name() shouldBe "posix:permissions"
            attribute.value() shouldBe setOf(PosixFilePermission.OWNER_READ)
            JdkAttributes.attributeOf(null).toList() shouldBe emptyList()
        }
    }
})
