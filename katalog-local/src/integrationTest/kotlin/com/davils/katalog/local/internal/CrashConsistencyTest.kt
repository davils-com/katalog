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

import com.davils.katalog.local.internal.fixture.ChildJvm
import com.davils.katalog.local.internal.fixture.Disks
import com.davils.katalog.local.internal.host.HostOptions
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import java.nio.file.Files
import kotlin.io.path.readBytes
import kotlin.io.path.writeText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val NAME: String = "data"
private const val OLD: String = "old content"
private const val KILLS: Int = 5

private val sweeping: HostOptions = HostOptions(stagingGrace = Duration.ZERO, nowMillis = { Long.MAX_VALUE })

class CrashConsistencyTest : FunSpec({
    context("a process killed while it writes").config(enabledIf = { Disks.isSecure }) {
        test("leaves the old content and a staging file that the next mount sweeps") {
            val root = Disks.temporary("katalog-crash")
            root.resolve(NAME).writeText(OLD)

            ChildJvm.start("staged", root, NAME).use { child ->
                child.awaitMarker() shouldBe true
                child.kill()
            }

            Files.readString(root.resolve(NAME)) shouldBe OLD
            Disks.count(root) shouldBe 2
            Disks.host(root, sweeping).close()
            Disks.count(root) shouldBe 1
        }

        test("leaves either the old or the new content, never a part of it") {
            val root = Disks.temporary("katalog-rewrite")
            val target = root.resolve(NAME)

            repeat(KILLS) {
                ChildJvm.start("rewriting", root, NAME).use { child ->
                    child.awaitMarker() shouldBe true
                    delay(150.milliseconds)
                    child.kill()
                }
                val content = target.takeIf { path -> Files.exists(path) }?.readBytes() ?: ByteArray(0)
                (content.toSet().size <= 1) shouldBe true
            }
            val host = Disks.host(root, sweeping)

            Disks.names(host) shouldBe listOf(NAME)
            host.close()
        }
    }
})
