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

package com.davils.katalog.testing.contract

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.testing.ContractViolation
import com.davils.katalog.testing.ProviderFixture
import com.davils.katalog.testing.ProviderSeed
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.append
import kotlinx.io.bytestring.buildByteString

internal class ContractSubject(private val fixture: ProviderFixture, val chunkSize: Int) {
    suspend fun <T> use(block: suspend (FileProvider) -> T): T {
        val provider = fixture.provider(ProviderSeed.STANDARD)
        try {
            return block(provider)
        } finally {
            withContext(NonCancellable) { provider.close() }
        }
    }

    suspend inline fun <reified P : FileProvider> useAs(crossinline block: suspend (P) -> Unit) {
        use { provider ->
            val capable = provider as? P ?: throw ContractViolation("The provider lacks a capability it declares")
            block(capable)
        }
    }

    suspend fun chunksOf(
        provider: FileProvider,
        path: RelativePath,
        offset: Long = 0L,
        length: Long? = null,
    ): List<ByteString> {
        val results = provider.read(path = path, offset = offset, length = length, chunkSize = chunkSize).toList()
        return results.map { result -> Expect.success(result, "reading the file") }
    }

    suspend fun bytesOf(provider: FileProvider, path: RelativePath): ByteString {
        val chunks = chunksOf(provider, path)
        return buildByteString { chunks.forEach { chunk -> append(chunk) } }
    }

    suspend fun firstResult(provider: FileProvider, path: RelativePath): ProviderResult<ByteString>? {
        val results = provider.read(path = path, offset = 0L, length = null, chunkSize = chunkSize).toList()
        return results.firstOrNull()
    }
}
