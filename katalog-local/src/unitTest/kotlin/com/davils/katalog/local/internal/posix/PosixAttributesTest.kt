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

package com.davils.katalog.local.internal.posix

import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.katalog.local.internal.host.NodeKind
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions

class PosixAttributesTest : FunSpec({
    context("the attributes of the JDK") {
        test("map to the kind, the size, the time, the permissions and the identity") {
            val posix = PosixFilePermissions.fromString("rw-r-----")

            val attributes = PosixAttributes.of(FakeAttributes(NodeKind.File), posix)

            attributes.kind shouldBe NodeKind.File
            attributes.size shouldBe SIZE
            attributes.modifiedMillis shouldBe MODIFIED
            attributes.permissions shouldBe setOf(
                HostPermission.OwnerRead,
                HostPermission.OwnerWrite,
                HostPermission.GroupRead,
            )
            attributes.identity shouldBe NodeIdentity("(dev=1,ino=2)")
        }

        test("tell every kind apart and keep a missing identity") {
            NodeKind.entries.forEach { kind -> PosixAttributes.of(FakeAttributes(kind), emptySet()).kind shouldBe kind }
            PosixAttributes.of(FakeAttributes(NodeKind.File, key = null), emptySet()).identity shouldBe null
        }
    }

    context("the permissions of Katalog") {
        test("map to the permissions of POSIX and back") {
            val all = HostPermission.entries.toSet()

            PosixAttributes.posixOf(all) shouldBe PosixFilePermission.entries.toSet()
            PosixAttributes.attributeOf(HostPermission.ownerOnlyFile).value() shouldBe
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
        }
    }
})
