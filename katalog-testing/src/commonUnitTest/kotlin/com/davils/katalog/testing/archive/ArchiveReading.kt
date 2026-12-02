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

package com.davils.katalog.testing.archive

import com.davils.katalog.archive.ZipProvider
import com.davils.katalog.archive.zipOpener
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.append
import kotlinx.io.bytestring.buildByteString

private const val CHUNK: Int = 1_024

internal suspend fun openedOf(archive: ByteString): ProviderResult<*>? = zipOpener().open(ByteArchiveSource(archive))

internal suspend fun providerOf(archive: ByteString): ZipProvider {
    val opened = openedOf(archive).shouldBeInstanceOf<ProviderResult.Success<*>>()
    return opened.value.shouldBeInstanceOf<ZipProvider>()
}

internal suspend fun ZipProvider.content(name: String): ByteString {
    val results = read(path = RelativePath.parse(name), offset = 0L, length = null, chunkSize = CHUNK).toList()
    return buildByteString { results.forEach { result -> append((result as ProviderResult.Success).value) } }
}

internal suspend fun ZipProvider.failureOf(name: String): FileFailure? {
    val results = read(path = RelativePath.parse(name), offset = 0L, length = null, chunkSize = CHUNK).toList()
    return (results.last() as? ProviderResult.Failure)?.failure
}

internal fun failureOf(result: ProviderResult<*>?): FileFailure? = (result as? ProviderResult.Failure)?.failure
