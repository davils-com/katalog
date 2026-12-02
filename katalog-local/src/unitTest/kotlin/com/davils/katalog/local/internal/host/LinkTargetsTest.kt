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

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val DRIVE: String = """C:\"""

private fun posix(target: String): LinkTarget? = LinkTargets.parse(target, PathStyle.Posix, driveText = "/")

private fun windows(target: String): LinkTarget? = LinkTargets.parse(target, PathStyle.Windows, driveText = DRIVE)

class LinkTargetsTest : FunSpec({
    context("a POSIX target") {
        test("is absolute when it starts with a slash") {
            posix("/etc//passwd") shouldBe LinkTarget(rootText = "/", names = listOf("etc", "passwd"))
            posix("../a/./b") shouldBe LinkTarget(rootText = null, names = listOf("..", "a", ".", "b"))
        }

        test("is refused when it is empty, too long or holds a NUL") {
            posix("") shouldBe null
            posix("a\u0000b") shouldBe null
            posix(
                "a".repeat(LocalLimits.MAX_LINK_TARGET_LENGTH),
            ) shouldBe LinkTarget(null, listOf("a".repeat(LocalLimits.MAX_LINK_TARGET_LENGTH)))
            posix("a".repeat(LocalLimits.MAX_LINK_TARGET_LENGTH + 1)) shouldBe null
        }
    }

    context("a Windows target") {
        test("is absolute with a drive, also behind the prefixes of the object manager") {
            windows("""d:\data\x""") shouldBe LinkTarget(rootText = """D:\""", names = listOf("data", "x"))
            windows("""\??\C:\data""") shouldBe LinkTarget(rootText = DRIVE, names = listOf("data"))
            windows("""\\?\C:/data""") shouldBe LinkTarget(rootText = DRIVE, names = listOf("data"))
            windows("e:/x") shouldBe LinkTarget(rootText = """E:\""", names = listOf("x"))
            windows("""ab\c""") shouldBe LinkTarget(rootText = null, names = listOf("ab", "c"))
        }

        test("is rooted on the drive of the root when it starts with a separator") {
            windows("""\data""") shouldBe LinkTarget(rootText = DRIVE, names = listOf("data"))
            windows("/data") shouldBe LinkTarget(rootText = DRIVE, names = listOf("data"))
        }

        test("is relative without a root") {
            windows("""..\x""") shouldBe LinkTarget(rootText = null, names = listOf("..", "x"))
            windows("x") shouldBe LinkTarget(rootText = null, names = listOf("x"))
        }

        test("is refused for shares, drive-relative paths and prefixed paths without a drive") {
            windows("""\\server\share""") shouldBe null
            windows("//server/share") shouldBe null
            windows("C:data") shouldBe null
            windows("""\??\UNC\server\share""") shouldBe null
            windows("1:x") shouldBe null
            windows("C:") shouldBe null
        }
    }

    context("combining names") {
        test("drops the current directory and climbs no higher than the base") {
            LinkTargets.combine(base = listOf("a", "b"), names = listOf(".", "..", "c")) shouldBe listOf("a", "c")
            LinkTargets.combine(base = emptyList(), names = listOf("..", "..", "x")) shouldBe listOf("x")
        }
    }
})
