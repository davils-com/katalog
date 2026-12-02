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

package com.davils.katalog.web

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.file.failureOrNull
import com.davils.katalog.core.fileSystem
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.failureOrNull
import com.davils.katalog.web.internal.OpfsFailures
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.withContext
import kotlin.time.Duration

private val A: RelativePath = RelativePath.parse("a.md")
private val unavailable: FileFailure = FileFailure.Unavailable(OpfsFailures.NO_FILE_SYSTEM)

class OpfsUnavailableTest : FunSpec({
    coroutineTestScope = true

    context("on the hosts of the tests, the JVM and Node.js") {
        test("every call of the provider is unavailable") {
            val provider = opfsProvider()

            provider.attributes(RelativePath.EMPTY).failureOrNull() shouldBe unavailable
            provider.list(RelativePath.EMPTY).failureOrNull() shouldBe unavailable
            val chunks = provider.read(path = A, offset = 0, length = null, chunkSize = 1).toList()
            chunks.single().failureOrNull() shouldBe unavailable
            provider.write(path = A, chunks = flowOf(), mode = WriteMode.Replace, maxSize = 1).failureOrNull() shouldBe
                unavailable
            provider.createDirectory(A).failureOrNull() shouldBe unavailable
            provider.delete(A).failureOrNull() shouldBe unavailable
            provider.move(source = A, target = RelativePath.parse("b"), isOverwriting = false).failureOrNull() shouldBe
                unavailable
            provider.lock(A, isShared = false, timeout = Duration.ZERO).failureOrNull() shouldBe unavailable
            provider.watch().failureOrNull() shouldBe unavailable
            provider.usage().failureOrNull() shouldBe unavailable
            provider.requestPersistence().failureOrNull() shouldBe unavailable
            provider.isPersisted().failureOrNull() shouldBe unavailable
        }

        test("a mount of the provider attaches and answers unavailable") {
            val context = currentCoroutineContext()
            val scheduler = checkNotNull(context[TestCoroutineScheduler])
            val scheme = Scheme.of("app")
            val files = fileSystem(CoroutineScope(context)) {
                timeSource = scheduler.timeSource
                mount(scheme) { opfs() }
            }
            try {
                files.stat(Path.of(scheme, A)).failureOrNull()?.failure shouldBe unavailable
            } finally {
                withContext(NonCancellable) { files.close() }
            }
        }
    }
})
