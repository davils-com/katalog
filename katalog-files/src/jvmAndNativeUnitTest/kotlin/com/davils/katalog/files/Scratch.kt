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
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.spec.style.scopes.FunSpecContainerScope
import io.kotest.matchers.shouldBe
import kotlin.coroutines.EmptyCoroutineContext

internal const val SCRATCH_PREFIX: String = "files-test-"
internal const val CONTENT: String = "content"
internal const val OTHER_CONTENT: String = "other"

internal fun files(block: LocalFilesBuilder.() -> Unit = {}): LocalFiles = localFiles(EmptyCoroutineContext, block)

internal fun FunSpec.onEveryBackend(
    configure: LocalFilesBuilder.() -> Unit = {},
    suite: suspend FunSpecContainerScope.(LocalFiles) -> Unit,
) {
    val backends = generateSequence(platformBackend()) { backend -> backend.fallback }
    backends.forEach { backend ->
        val builder = LocalFilesBuilder(EmptyCoroutineContext)
        builder.configure()
        val files = LocalFiles(configuration = builder.build(), backend = backend)
        context(backend.capabilities.backend.name) { suite(files) }
    }
}

internal suspend fun LocalFiles.scratch(block: suspend LocalFiles.(FilePath) -> Unit) {
    val outcome = withTemporaryDirectory(prefix = SCRATCH_PREFIX) { directory -> block(directory) }
    outcome.getOrThrow()
}

internal infix fun FilesResult<*>.shouldFailWith(error: FileError) {
    errorOrNull() shouldBe error
}

internal suspend fun LocalFiles.file(path: FilePath, text: String = CONTENT): FilePath {
    writeText(path, text).getOrThrow()
    return path
}

internal suspend fun LocalFiles.directory(path: FilePath): FilePath {
    createDirectory(path).getOrThrow()
    return path
}
