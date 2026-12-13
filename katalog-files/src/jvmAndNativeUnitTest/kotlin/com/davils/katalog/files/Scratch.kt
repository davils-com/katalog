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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.platformBackend
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.spec.style.scopes.FunSpecContainerScope
import io.kotest.matchers.shouldBe
import kotlin.coroutines.EmptyCoroutineContext

internal const val SCRATCH_PREFIX: String = "files-test-"
internal const val CONTENT: String = "content"
internal const val OTHER_CONTENT: String = "other"

internal fun disk(block: DiskBuilder.() -> Unit = {}): Disk = Disk(EmptyCoroutineContext, block)

internal fun FunSpec.onEveryBackend(
    configure: DiskBuilder.() -> Unit = {},
    suite: suspend FunSpecContainerScope.(Disk) -> Unit,
) {
    val backends = generateSequence(platformBackend()) { backend -> backend.fallback }
    backends.forEach { backend ->
        val builder = DiskBuilder(EmptyCoroutineContext)
        builder.configure()
        val disk = Disk(configuration = builder.build(), backend = backend)
        context(backend.capabilities.backend.name) { suite(disk) }
    }
}

internal fun Disk.limited(block: DiskLimitsBuilder.() -> Unit): Disk {
    val builder = DiskBuilder(EmptyCoroutineContext)
    builder.limits(block)
    return Disk(configuration = builder.build(), backend = backend)
}

internal suspend fun Disk.scratch(block: suspend Disk.(DiskDirectory) -> Unit) {
    val roomy = Disk(configuration = DiskBuilder(EmptyCoroutineContext).build(), backend = backend)
    roomy.withTempDirectory(prefix = SCRATCH_PREFIX) { directory -> block(directory(directory.path)) }
}

internal inline fun failing(error: FileError, block: () -> Unit): FileException {
    val failure = shouldThrow<FileException> { block() }
    failure.error shouldBe error
    return failure
}

internal suspend fun DiskDirectory.written(name: String, text: String = CONTENT): DiskFile {
    val created = file(name)
    created.write(text)
    return created
}

internal suspend fun DiskDirectory.created(name: String): DiskDirectory {
    val made = directory(name)
    made.create()
    return made
}

internal val Disk.foreignPath: FilePath
    get() = when (style) {
        PathStyle.Posix -> FilePath.parse("C:\\a", PathStyle.Windows)
        PathStyle.Windows -> FilePath.parse("/a", PathStyle.Posix)
    }

internal val Disk.hasKeys: Boolean
    get() = capabilities.backend != FilesBackend.Jdk || style == PathStyle.Posix
