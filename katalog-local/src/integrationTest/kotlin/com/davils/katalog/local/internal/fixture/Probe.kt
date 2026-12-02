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

package com.davils.katalog.local.internal.fixture

import com.davils.katalog.local.internal.fixture.Disks.value
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.LockMode
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.time.Duration.Companion.seconds

private const val CONTENT_BYTES: Int = 4 * 1_024 * 1_024
private const val FOREVER_MILLIS: Long = 600_000

internal object Probe {
    private const val PROBE_MARKER: Int = 3

    @JvmStatic
    fun main(arguments: Array<String>) {
        val scenario = arguments[0]
        val host = Disks.host(Path.of(arguments[1]))
        val name = arguments[2]
        val marker = Path.of(arguments[PROBE_MARKER])
        when (scenario) {
            "staged" -> staged(host, name, marker)
            "rewriting" -> rewriting(host, name, marker)
            "locked" -> locked(host, name, marker)
        }
    }

    private fun staged(host: LocalHost, name: String, marker: Path) {
        val staged = host.stage(listOf(name), maxBytes = CONTENT_BYTES.toLong()).value()
        staged.write(ByteArray(CONTENT_BYTES) { 'N'.code.toByte() }).value()
        Files.writeString(marker, "staged")
        Thread.sleep(FOREVER_MILLIS)
    }

    private fun rewriting(host: LocalHost, name: String, marker: Path) {
        var round = 0
        while (round >= 0) {
            val letter = 'B'.takeIf { round % 2 == 1 } ?: 'A'
            host.write(listOf(name), ByteArray(CONTENT_BYTES) { letter.code.toByte() }).value()
            if (round == 0) Files.writeString(marker, "rewriting")
            round += 1
        }
    }

    private fun locked(host: LocalHost, name: String, marker: Path) {
        runBlocking { host.locked(name, LockMode.Exclusive, timeout = 5.seconds).value() }
        Files.writeString(marker, "locked")
        Thread.sleep(FOREVER_MILLIS)
    }
}
