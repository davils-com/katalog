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

package com.davils.katalog.local.internal

import com.davils.katalog.local.SymbolicLinkPolicy
import com.davils.katalog.local.internal.fixture.Disks
import com.davils.katalog.local.internal.fixture.Disks.failure
import com.davils.katalog.local.internal.fixture.Disks.value
import com.davils.katalog.local.internal.fixture.locked
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.LockMode
import com.davils.katalog.local.internal.host.NodeKind
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.nio.file.LinkOption
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration

private const val NOTES: String = "notes"
private const val HELLO: String = "hello"
private const val INNER: String = "inner"
private const val LINK: String = "link"

class JdkDiskTest : FunSpec({
    context("the disk of the JDK").config(enabledIf = { Disks.isSecure }) {
        test("writes atomically for the owner only, reads, lists and moves") {
            val root = Disks.temporary("katalog-disk")
            val inner = root.resolve(INNER)
            val host = Disks.host(root, HostOptions(isOwnerOnly = true))

            host.write(listOf(NOTES), HELLO.encodeToByteArray()).value()
            host.createDirectory(listOf(INNER)).value()
            host.move(from = listOf(NOTES), to = listOf(INNER, NOTES), replaces = false).value()

            inner.resolve(NOTES).readText() shouldBe HELLO
            Disks.permissions(inner) shouldBe "rwx------"
            Disks.permissions(inner.resolve(NOTES)) shouldBe "rw-------"
            Disks.text(host, INNER, NOTES).value() shouldBe HELLO
            Disks.names(host, INNER) shouldBe listOf(NOTES)
            host.stat(emptyList()).value().kind shouldBe NodeKind.Directory
            host.setPermissions(listOf(INNER, NOTES), HostPermission.sharedFile).value()
            Disks.permissions(inner.resolve(NOTES)) shouldBe "rw-r--r--"
            host.delete(listOf(INNER, NOTES)).value()
            host.delete(listOf(INNER)).value()
            Disks.count(root) shouldBe 0
            host.close()
        }

        test("creates and follows links inside the root and denies the ones that leave it") {
            val root = Disks.temporary("katalog-links")
            val outside = Disks.temporary("katalog-outside")
            outside.resolve(NOTES).writeText("secret")
            root.resolve(NOTES).writeText(HELLO)
            Files.createSymbolicLink(root.resolve("escape"), outside.resolve(NOTES))
            val host = Disks.host(root)
            val strict = Disks.host(root, HostOptions(links = SymbolicLinkPolicy.DoNotFollow))

            host.createLink(listOf(LINK), NOTES).value()

            Files.isSymbolicLink(root.resolve(LINK)) shouldBe true
            host.readLink(listOf(LINK)).value() shouldBe NOTES
            Disks.text(host, LINK).value() shouldBe HELLO
            Disks.text(host, "escape").failure() shouldBe HostFailure.Confinement
            Disks.text(strict, LINK).failure() shouldBe HostFailure.WrongKind
            host.write(listOf(LINK), HELLO.encodeToByteArray()).failure() shouldBe HostFailure.WrongKind
            Files.isSymbolicLink(root.resolve(LINK)) shouldBe true
            host.close()
            strict.close()
        }

        test("sweeps staging files left behind and locks a file within the process") {
            val root = Disks.temporary("katalog-sweep")
            val orphan = root.resolve(".katalog-staging.orphan.part")
            orphan.writeText("partial")
            val host = Disks.host(root, HostOptions(stagingGrace = Duration.ZERO, nowMillis = { Long.MAX_VALUE }))

            val lock = host.locked(NOTES, LockMode.Exclusive, Duration.ZERO).value()

            orphan.exists() shouldBe false
            Files.exists(root.resolve(NOTES), LinkOption.NOFOLLOW_LINKS) shouldBe true
            lock.close()
            host.close()
        }
    }
})
