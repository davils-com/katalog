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

package com.davils.katalog.files.internal.posix

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val BTRFS: String = "btrfs"
private const val HOME: String = "/home"
private const val TMPFS: String = "tmpfs"
private const val EXT4: String = "ext4"

private const val TABLE: String = """22 1 259:2 / / rw,relatime shared:1 - ext4 /dev/root rw
35 22 0:31 / /home rw,relatime shared:2 - btrfs /dev/sda1 rw
36 22 0:32 / /mnt/with\040space rw - tmpfs tmp\134fs rw
broken line without separator
37 22 0:33 / - incomplete"""

class MountTableTest : FunSpec({
    val mounts = MountTable.parse(TABLE)

    context("parsing the mount table") {
        test("reads the point, type and source of every complete line") {
            mounts shouldContainExactly listOf(
                Mount(point = "/", type = EXT4, source = "/dev/root"),
                Mount(point = HOME, type = BTRFS, source = "/dev/sda1"),
                Mount(point = "/mnt/with space", type = TMPFS, source = "tmp\\fs"),
            )
        }

        test("keeps a backslash that starts no octal escape") {
            MountTable.parse("1 1 0:1 / /a\\x rw - t s\\1 rw").single() shouldBe
                Mount(point = "/a\\x", type = "t", source = "s\\1")
        }
    }

    context("finding the mount of a path") {
        test("takes the longest mount point the path lies below") {
            MountTable.find(mounts, "/home/user/file")?.type shouldBe BTRFS
            MountTable.find(mounts, HOME)?.type shouldBe BTRFS
            MountTable.find(mounts, "/homework")?.type shouldBe EXT4
            MountTable.find(mounts, "/mnt/with space/a")?.type shouldBe TMPFS
        }

        test("finds nothing in an empty table") {
            MountTable.find(emptyList(), "/a") shouldBe null
        }
    }
})
