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
import com.davils.katalog.local.internal.fixture.Swapper
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.valueOrNull
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText

private const val SECRET: String = "secret"
private const val INSIDE: String = "inside"
private const val SWAPPED: String = "a"
private const val FILE: String = "f"
private const val ROUNDS: Int = 2_000

private fun outsideIsUntouched(outside: Path): Boolean {
    val names = Files.list(outside).use { entries -> entries.map { entry -> entry.fileName.toString() }.toList() }
    return names == listOf(FILE) && outside.resolve(FILE).readText() == SECRET
}

private fun LocalHost.operate(round: Int): String? {
    val text = Disks.text(this, SWAPPED, FILE).valueOrNull()
    write(listOf(SWAPPED, "w$round"), INSIDE.encodeToByteArray())
    createDirectory(listOf(SWAPPED, "d$round"))
    createLink(listOf(SWAPPED, "l$round"), FILE)
    delete(listOf(SWAPPED, FILE))
    move(from = listOf(SWAPPED, "w$round"), to = listOf(SWAPPED, FILE), replaces = true)
    setPermissions(listOf(SWAPPED, FILE), HostPermission.ownerOnlyFile)
    return text
}

class ConfinementRaceTest : FunSpec({
    context("a directory swapped for a link while operations run").config(enabledIf = { Disks.isSecure }) {
        listOf(SymbolicLinkPolicy.FollowInsideRoot, SymbolicLinkPolicy.DoNotFollow).forEach { policy ->
            test("never lets an operation leave the root under $policy") {
                val root = Disks.temporary("katalog-race")
                val outside = Disks.temporary("katalog-race-outside")
                outside.resolve(FILE).writeText(SECRET)
                Files.createDirectory(root.resolve(SWAPPED))
                val swapped = root.resolve(SWAPPED)
                swapped.resolve(FILE).writeText(INSIDE)
                val host = Disks.host(root, HostOptions(links = policy))
                val swapper = Swapper(root, outside, SWAPPED)

                val texts = (0 until ROUNDS).map { round -> host.operate(round) }
                val swaps = swapper.stop()

                texts.count { text -> text == SECRET } shouldBe 0
                (INSIDE in texts) shouldBe true
                (swaps > 0) shouldBe true
                outsideIsUntouched(outside) shouldBe true
                host.close()
            }
        }
    }
})
