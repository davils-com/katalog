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

package com.davils.katalog.local.fixture

import com.davils.katalog.directories.HostPath
import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FileException
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.list
import com.davils.katalog.files.realPath
import com.davils.katalog.files.withTempDirectory
import com.davils.katalog.files.write
import io.kotest.assertions.throwables.shouldThrow
import kotlin.coroutines.EmptyCoroutineContext

internal const val ROOT_TEXT: String = "/srv/katalog"
internal const val WINDOWS_ROOT_TEXT: String = """C:\srv\katalog"""
private const val SCRATCH_PREFIX: String = "local-test-"

internal val posixRoot: HostPath = HostPath.parse(ROOT_TEXT, PathStyle.Posix)
internal val windowsRoot: HostPath = HostPath.parse(WINDOWS_ROOT_TEXT, PathStyle.Windows)

internal val testDisk: Disk = Disk(EmptyCoroutineContext)

internal val isPosix: Boolean = testDisk.style == PathStyle.Posix

internal val DiskDirectory.hostPath: HostPath get() = HostPath.parse(path.toString(), path.style)

internal suspend fun scratch(block: suspend (DiskDirectory) -> Unit) {
    testDisk.withTempDirectory(prefix = SCRATCH_PREFIX) { directory -> block(testDisk.directory(directory.realPath())) }
}

internal suspend fun limitFailure(): FileException = testDisk.withTempDirectory(
    prefix = SCRATCH_PREFIX,
) { directory ->
    directory.file("a").write(HELLO)
    directory.file("b").write(HELLO)
    val narrow = Disk(EmptyCoroutineContext) { limits { maxListEntries = 1 } }
    shouldThrow<FileException> { narrow.directory(directory.path).list() }
}

internal suspend fun missingFailure(): FileException = testDisk.withTempDirectory(
    prefix = SCRATCH_PREFIX,
) { directory ->
    val missing = directory.file("missing")
    shouldThrow<FileException> { missing.open() }
}
