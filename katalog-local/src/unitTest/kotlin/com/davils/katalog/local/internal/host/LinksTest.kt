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

package com.davils.katalog.local.internal.host

import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.SymbolicLinkPolicy
import com.davils.katalog.local.internal.host.fixture.CONTENT
import com.davils.katalog.local.internal.host.fixture.DiskCall
import com.davils.katalog.local.internal.host.fixture.FILE
import com.davils.katalog.local.internal.host.fixture.INNER
import com.davils.katalog.local.internal.host.fixture.LinkTree
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.value
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val LINK: String = "link"
private const val HOSTS: String = "hosts"
private const val LOCALHOST: String = "localhost"
private const val INNER_FILE: String = "inner/file"

class LinksTest : FunSpec({
    context("a link followed inside the root") {
        test("reaches a relative or an absolute target below the root") {
            val tree = LinkTree()
            tree.link(LINK to INNER)
            tree.link("absolute" to "/srv/katalog/inner")
            tree.disk.link(tree.inner, "back", target = "../inner/./file")

            tree.read(LINK, FILE).value() shouldBe CONTENT
            tree.read("absolute", FILE).value() shouldBe CONTENT
            tree.read(INNER, "back").value() shouldBe CONTENT
            tree.host
                .stat(listOf(LINK))
                .value()
                .kind shouldBe NodeKind.Directory
            tree.host
                .stat(listOf(LINK), followsLinks = false)
                .value()
                .kind shouldBe NodeKind.SymbolicLink
        }

        test("is denied when its target leaves the root") {
            val tree = LinkTree()
            tree.link("up" to "../../etc")
            tree.link("etc" to "/etc/passwd")
            tree.link("sibling" to "/srv/katalogue")

            tree.read("up", "passwd").failure() shouldBe HostFailure.Confinement
            tree.read("etc").failure() shouldBe HostFailure.Confinement
            tree.read("sibling").failure() shouldBe HostFailure.Confinement
        }

        test("passes through a link to the root but is denied as the root itself") {
            val tree = LinkTree()
            tree.link("self" to ".")

            tree.read("self", INNER, FILE).value() shouldBe CONTENT
            tree.host.stat(listOf("self")).failure() shouldBe HostFailure.Confinement
        }

        test("is denied when its target is unusable") {
            val tree = LinkTree()
            tree.link("empty" to "")
            tree.link("control" to "inner/\u0001")
            tree.link("staging" to "inner/" + ReservedNames.staging("x"))

            tree.read("empty").failure() shouldBe HostFailure.Confinement
            tree.read("control").failure() shouldBe HostFailure.Confinement
            tree.read("staging").failure() shouldBe HostFailure.Confinement
        }

        test("gives up after the most hops") {
            val tree = LinkTree()
            val last = LocalLimits.MAX_LINK_HOPS
            tree.link("hop0" to INNER_FILE)
            for (hop in 1..last) tree.link("hop$hop" to "hop${hop - 1}")
            tree.link("loop" to "loop")

            tree.read("hop${last - 1}").value() shouldBe CONTENT
            tree.read("hop$last").failure() shouldBe HostFailure.LinkLoop
            tree.read("loop").failure() shouldBe HostFailure.LinkLoop
        }

        test("reports a link that cannot be read") {
            val tree = LinkTree()
            tree.link(LINK to INNER)
            tree.disk.fail(DiskCall.ReadLink, HostFailure.Io)

            tree.read(LINK, FILE).failure() shouldBe HostFailure.Io
        }

        test("compares the root without letter case on Windows") {
            val tree = LinkTree(style = PathStyle.Windows)
            tree.link(LINK to """c:\SRV\Katalog\inner\file""")
            tree.link("other" to """D:\inner\file""")

            tree.read(LINK).value() shouldBe CONTENT
            tree.read("other").failure() shouldBe HostFailure.Confinement
        }
    }

    context("a policy that does not follow") {
        test("denies a link inside a path and refuses a link at its end that needs a file") {
            val tree = LinkTree(SymbolicLinkPolicy.DoNotFollow)
            tree.link(LINK to INNER)
            tree.link("leaf" to INNER_FILE)

            tree.read(LINK, FILE).failure() shouldBe HostFailure.Confinement
            tree.read("leaf").failure() shouldBe HostFailure.WrongKind
            tree.host
                .stat(listOf("leaf"))
                .value()
                .kind shouldBe NodeKind.SymbolicLink
            tree.host.list(listOf(LINK)).failure() shouldBe HostFailure.NotDirectory
        }
    }

    context("a policy that follows everywhere") {
        test("leaves the root from the root of the file system") {
            val tree = LinkTree(SymbolicLinkPolicy.Follow)
            val system = tree.disk.root(HostPath.parse("/", PathStyle.Posix))
            val etc = tree.disk.directory(system, "etc")
            tree.disk.file(etc, HOSTS, content = LOCALHOST)
            tree.link(HOSTS to "/etc/hosts")
            tree.link("up" to "../../etc/hosts")
            tree.link("top" to "/")

            tree.read(HOSTS).value() shouldBe LOCALHOST
            tree.read("up").value() shouldBe LOCALHOST
            tree.read(LINK).failure() shouldBe HostFailure.NotFound
            tree.read("top").failure() shouldBe HostFailure.Confinement
            tree.disk.openHandles shouldBe 1
        }

        test("reports a root of the file system that cannot be opened") {
            val tree = LinkTree(SymbolicLinkPolicy.Follow)
            tree.link(HOSTS to "/etc/hosts")

            tree.read(HOSTS).failure() shouldBe HostFailure.NotFound
        }
    }

    context("walking a path") {
        test("refuses a file in the middle and a race that replaced a directory") {
            val tree = LinkTree()

            tree.read(INNER, FILE, "more").failure() shouldBe HostFailure.NotDirectory
            tree.disk.fail(DiskCall.OpenDirectory, HostFailure.Io)
            tree.read(INNER, FILE).failure() shouldBe HostFailure.Confinement
            tree.disk.fail(DiskCall.OpenDirectory, HostFailure.NotFound)
            tree.read(INNER, FILE).failure() shouldBe HostFailure.NotFound
            tree.read("missing", FILE).failure() shouldBe HostFailure.NotFound
            tree.disk.openHandles shouldBe 1
        }
    }
})
