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

import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.files.Disk
import com.davils.katalog.files.NativeUse
import com.davils.katalog.files.toFilePath
import com.davils.katalog.files.write
import com.davils.katalog.local.LocalProvider
import com.davils.katalog.local.internal.fixture.Disks.written
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.io.bytestring.ByteString
import java.nio.file.Files
import java.nio.file.Path
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.seconds

private const val CONTENT_BYTES: Int = 4 * 1_024 * 1_024

internal object Probe {
    private const val PROBE_MARKER: Int = 3

    @JvmStatic
    fun main(arguments: Array<String>) {
        val scenario = arguments[0]
        val root = Path.of(arguments[1])
        val provider by lazy { Disks.provider(root) }
        val name = arguments[2]
        val marker = Path.of(arguments[PROBE_MARKER])
        runBlocking {
            when (scenario) {
                "staged" -> staged(provider, name, marker)
                "rewriting" -> rewriting(provider, name, marker)
                "locked" -> locked(provider, name, marker)
                "jdk" -> opened(NativeUse.Never, root.resolve(name), marker)
                "native" -> opened(NativeUse.Prefer, root.resolve(name), marker)
            }
        }
    }

    private suspend fun staged(provider: LocalProvider, name: String, marker: Path) {
        val content = flow {
            emit(ByteString(ByteArray(CONTENT_BYTES) { 'N'.code.toByte() }))
            mark(marker, "staged")
            awaitCancellation()
        }
        val written = provider.write(
            path = RelativePath.parse(name),
            chunks = content,
            mode = WriteMode.Replace,
            maxSize = CONTENT_BYTES.toLong(),
        )
        succeeded(written, "the staged write")
    }

    private suspend fun rewriting(provider: LocalProvider, name: String, marker: Path) {
        var round = 0
        while (round >= 0) {
            val letter = 'B'.takeIf { round % 2 == 1 } ?: 'A'
            succeeded(provider.written(name, letter.toString().repeat(CONTENT_BYTES)), "a rewrite")
            if (round == 0) mark(marker, "rewriting")
            round += 1
        }
    }

    private suspend fun locked(provider: LocalProvider, name: String, marker: Path) {
        succeeded(provider.written(name, "lock"), "the write of the lock")
        succeeded(provider.lock(RelativePath.parse(name), isShared = false, timeout = 5.seconds), "the lock")
        mark(marker, "locked")
        awaitCancellation()
    }

    private suspend fun opened(use: NativeUse, target: Path, marker: Path) {
        val disk = Disk(EmptyCoroutineContext) { native = use }
        disk.file(target.toFilePath()).write("opened")
        mark(marker, "opened")
    }

    private fun succeeded(result: ProviderResult<*>, what: String) {
        check(result is ProviderResult.Success) { "$what failed with $result" }
    }

    private suspend fun mark(marker: Path, text: String) {
        runInterruptible { Files.writeString(marker, text) }
    }
}
