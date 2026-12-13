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

import com.davils.katalog.core.file.FilePermission
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.local.LocalProvider
import com.davils.katalog.local.SymbolicLinkPolicy
import com.davils.katalog.local.internal.fixture.Disks
import com.davils.katalog.local.internal.fixture.Disks.written
import com.davils.katalog.local.internal.fixture.Swapper
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.decodeToString
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText

private const val SECRET: String = "secret"
private const val INSIDE: String = "inside"
private const val SWAPPED: String = "a"
private const val FILE: String = "f"
private const val ROUNDS: Int = 2_000
private const val MAX_ROUNDS: Int = 20_000

private val ownerOnly: FilePermissions = FilePermissions.of(listOf(FilePermission.OwnerRead, FilePermission.OwnerWrite))

private fun outsideIsUntouched(outside: Path): Boolean {
    val names = Files.list(outside).use { entries -> entries.map { entry -> entry.fileName.toString() }.toList() }
    return names == listOf(FILE) && outside.resolve(FILE).readText() == SECRET
}

private fun pathOf(name: String): RelativePath = RelativePath.parse("$SWAPPED/$name")

private suspend fun LocalProvider.text(): String {
    val chunks = read(path = pathOf(FILE), offset = 0, length = null, chunkSize = 64).toList()
    val failure = chunks.firstNotNullOfOrNull { chunk -> (chunk as? ProviderResult.Failure)?.failure }
    if (failure != null) return "failed with $failure"
    val values = chunks.mapNotNull { chunk -> (chunk as? ProviderResult.Success)?.value }
    return values.joinToString(separator = "") { chunk -> chunk.decodeToString() }
}

private fun listing(directory: Path): String {
    if (!Files.isDirectory(directory)) return "none"
    val names = Files.list(directory).use { entries -> entries.map { entry -> entry.fileName.toString() }.toList() }
    return names.sorted().joinToString()
}

private fun summary(texts: List<String>, swaps: Int, root: Path): String {
    val outcomes = texts.groupingBy { text -> text }.eachCount()
    val inside = listing(root.resolve(SWAPPED))
    val parked = listing(root.resolve("$SWAPPED.real"))
    return "reads $outcomes, swaps $swaps, root [${listing(root)}], $SWAPPED [$inside], parked [$parked]"
}

private suspend fun LocalProvider.operate(round: Int): String {
    val text = text()
    written(name = "$SWAPPED/w$round", text = INSIDE)
    createDirectory(pathOf("d$round"))
    createSymbolicLink(pathOf("l$round"), FILE)
    delete(pathOf(FILE))
    move(source = pathOf("w$round"), target = pathOf(FILE), isOverwriting = true)
    setPermissions(pathOf(FILE), ownerOnly)
    return text
}

private fun List<String>.isRacing(): Boolean {
    val isShort = size < ROUNDS
    val isStarved = INSIDE !in this && size < MAX_ROUNDS
    return isShort || isStarved
}

private suspend fun LocalProvider.raced(): List<String> {
    val texts = ArrayList<String>()
    while (texts.isRacing()) {
        texts.add(operate(texts.size))
    }
    return texts
}

class ConfinementRaceTest : FunSpec({
    context("a directory swapped for a link while operations run").config(enabledIf = { Disks.isConfined }) {
        listOf(SymbolicLinkPolicy.FollowInsideRoot, SymbolicLinkPolicy.DoNotFollow).forEach { policy ->
            test("never lets an operation leave the root under $policy") {
                val root = Disks.temporary("katalog-race")
                val outside = Disks.temporary("katalog-race-outside")
                outside.resolve(FILE).writeText(SECRET)
                val swapped = root.resolve(SWAPPED)
                Files.createDirectory(swapped)
                swapped.resolve(FILE).writeText(INSIDE)
                val provider = Disks.provider(root) { symbolicLinks = policy }
                val swapper = Swapper(root, outside, SWAPPED)

                val texts = provider.raced()
                val swaps = swapper.stop()

                withClue({ summary(texts, swaps, root) }) {
                    texts.count { text -> text == SECRET } shouldBe 0
                    (INSIDE in texts) shouldBe true
                    (swaps > 0) shouldBe true
                    outsideIsUntouched(outside) shouldBe true
                }
                provider.close()
            }
        }
    }
})
