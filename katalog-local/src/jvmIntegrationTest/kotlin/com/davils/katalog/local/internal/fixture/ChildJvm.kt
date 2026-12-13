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

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.exists
import kotlin.io.path.readText

private const val POLL_MILLIS: Long = 20
private const val WAIT_MILLIS: Long = 30_000
private const val OUTPUT: String = "output"
private val INHERITED: List<String> = listOf("java.library.path", "kreate.jni.useLibraryPath")

internal class ChildJvm(private val process: Process, private val marker: Path) : AutoCloseable {
    fun awaitMarker(): Boolean {
        val deadline = System.currentTimeMillis() + WAIT_MILLIS
        while (!marker.exists() && process.isAlive && System.currentTimeMillis() < deadline) Thread.sleep(POLL_MILLIS)
        return marker.exists()
    }

    fun output(): String {
        val output = marker.resolveSibling(OUTPUT)
        if (!output.exists()) return ""
        return output.readText()
    }

    fun kill() {
        process.destroyForcibly()
        process.waitFor(WAIT_MILLIS, TimeUnit.MILLISECONDS)
    }

    override fun close() {
        kill()
    }

    companion object {
        fun start(scenario: String, root: Path, name: String): ChildJvm {
            val marker = Files.createTempDirectory("katalog-marker").resolve("ready")
            val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
            val inherited = INHERITED.mapNotNull { key -> System.getProperty(key)?.let { value -> "-D$key=$value" } }
            val arguments = listOf(
                "-cp",
                System.getProperty("java.class.path"),
                Probe::class.java.name,
                scenario,
                root.toString(),
                name,
                marker.toString(),
            )
            val command = listOf(java) + inherited + arguments
            val builder = ProcessBuilder(command)
            builder.redirectErrorStream(true)
            builder.redirectOutput(marker.resolveSibling(OUTPUT).toFile())
            return ChildJvm(builder.start(), marker)
        }
    }
}
