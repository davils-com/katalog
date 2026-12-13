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
import com.davils.katalog.directories.toHostPath
import com.davils.katalog.files.Disk
import com.davils.katalog.files.PathStyle
import com.davils.katalog.local.LocalProvider
import com.davils.katalog.local.LocalProviderBuilder
import com.davils.katalog.local.WatcherPreference
import com.davils.katalog.local.localProvider
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.coroutines.EmptyCoroutineContext

private const val LIMIT: Long = 64L * 1_024L * 1_024L

internal object Disks {
    private val disk: Disk = Disk(EmptyCoroutineContext)

    val isPosix: Boolean = PathStyle.current == PathStyle.Posix
    val isConfined: Boolean = disk.capabilities.isConfined

    fun temporary(prefix: String): Path {
        val created = Files.createTempDirectory(prefix)
        return created.toRealPath()
    }

    fun provider(root: Path, block: LocalProviderBuilder.() -> Unit = {}): LocalProvider = localProvider {
        this.root = root.toHostPath()
        watcher = WatcherPreference.Disabled
        block()
    }

    suspend fun LocalProvider.written(name: String, text: String): ProviderResult<*> = write(
        path = RelativePath.parse(name),
        chunks = flowOf(text.encodeToByteString()),
        mode = WriteMode.Replace,
        maxSize = LIMIT,
    )

    fun permissions(path: Path): String = PosixFilePermissions.toString(Files.getPosixFilePermissions(path))

    fun count(directory: Path): Long = Files.list(directory).use { entries -> entries.count() }
}
