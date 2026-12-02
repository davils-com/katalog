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

package com.davils.katalog.local

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.directories.toHostPath
import com.davils.katalog.local.internal.fixture.Disks
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString
import java.nio.file.Files
import java.util.concurrent.Executors

private const val ROUNDS: Int = 40
private const val LIMIT: Long = 1_024
private const val WRITERS: Int = 2

private fun payloadOf(writer: Int): String = "writer-$writer-".repeat(n = 64)

class CreateNewRaceTest : FunSpec({
    context("two writers creating the same file") {
        test("let exactly one win and answer the other that the file already exists") {
            val root = Disks.temporary("katalog-create-new")
            val providers = List(WRITERS) { localProvider { this.root = root.toHostPath() } }
            val threads = Executors.newFixedThreadPool(WRITERS)
            threads.asCoroutineDispatcher().use { pool ->
                repeat(ROUNDS) { round ->
                    val name = "race-$round.txt"
                    val results = coroutineScope {
                        val writes = providers.mapIndexed { writer, provider ->
                            async(pool, start = CoroutineStart.DEFAULT) {
                                provider.write(
                                    path = RelativePath.parse(name),
                                    chunks = flowOf(payloadOf(writer).encodeToByteString()),
                                    mode = WriteMode.CreateNew,
                                    maxSize = LIMIT,
                                )
                            }
                        }
                        writes.awaitAll()
                    }

                    val outcomes = results.map { result -> result is ProviderResult.Success }
                    outcomes shouldContainExactlyInAnyOrder listOf(true, false)
                    val loser = results.single { result -> result is ProviderResult.Failure } as ProviderResult.Failure
                    loser.failure shouldBe FileFailure.AlreadyExists
                    val winner = outcomes.indexOf(true)
                    Files.readString(root.resolve(name)) shouldBe payloadOf(winner)
                }
            }
            providers.forEach { provider -> provider.close() }
            Disks.count(root) shouldBe ROUNDS.toLong()
        }
    }
})
