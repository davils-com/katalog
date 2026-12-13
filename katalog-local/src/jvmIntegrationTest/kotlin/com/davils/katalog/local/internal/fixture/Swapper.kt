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

import java.io.IOException
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

private const val PAUSE_NANOS: Int = 200_000

internal class Swapper(private val root: Path, private val outside: Path, private val name: String) {
    private val running = AtomicBoolean(true)
    private val count = AtomicInteger(0)
    private val worker = thread(isDaemon = true) { swapping() }

    fun stop(): Int {
        running.set(false)
        worker.join()
        return count.get()
    }

    private fun restored(directory: Path, parked: Path) {
        if (Files.exists(parked, LinkOption.NOFOLLOW_LINKS)) movedBack(directory, parked)
    }

    private fun movedBack(directory: Path, parked: Path) {
        try {
            if (Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) deletedTree(directory)
            Files.deleteIfExists(directory)
            Files.move(parked, directory, StandardCopyOption.ATOMIC_MOVE)
        } catch (expected: IOException) {
            return
        } catch (expected: UncheckedIOException) {
            return
        }
    }

    private fun deletedTree(directory: Path) {
        val paths = Files.walk(directory).use { found -> found.sorted(Comparator.reverseOrder()).toList() }
        paths.forEach { path ->
            try {
                Files.deleteIfExists(path)
            } catch (expected: IOException) {
                return@forEach
            }
        }
    }

    private fun swapping() {
        val directory = root.resolve(name)
        val parked = root.resolve("$name.real")
        while (running.get()) {
            val swapped = runCatching {
                Files.move(directory, parked, StandardCopyOption.ATOMIC_MOVE)
                Files.createSymbolicLink(directory, outside)
                Files.delete(directory)
                Files.move(parked, directory, StandardCopyOption.ATOMIC_MOVE)
            }
            if (swapped.isSuccess) count.incrementAndGet()
            if (swapped.isFailure) restored(directory, parked)
            Thread.sleep(0, PAUSE_NANOS)
        }
    }
}
