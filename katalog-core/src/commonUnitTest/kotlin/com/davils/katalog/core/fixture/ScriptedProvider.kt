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

package com.davils.katalog.core.fixture

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.LinkProvider
import com.davils.katalog.core.provider.LockableProvider
import com.davils.katalog.core.provider.MovableProvider
import com.davils.katalog.core.provider.PermissionProvider
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WritableProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

class ScriptedProvider(val memory: MemoryProvider = memoryProvider()) :
    WritableProvider,
    MovableProvider,
    LockableProvider,
    PermissionProvider,
    LinkProvider {
    private val failures: MutableMap<String, FileFailure> = mutableMapOf()
    private val kinds: MutableMap<String, FileKind> = mutableMapOf()
    private val growth: MutableMap<String, Long> = mutableMapOf()
    private val statCounts: MutableMap<String, Int> = mutableMapOf()
    private val extras: MutableMap<String, List<DirectoryEntry>> = mutableMapOf()

    fun extra(path: String, entry: DirectoryEntry) {
        extras[path] = extras[path].orEmpty() + entry
    }

    fun fail(operation: String, path: String, failure: FileFailure) {
        failures["$operation:$path"] = failure
    }

    fun failAfter(operation: String, path: String, calls: Int, failure: FileFailure) {
        failures["$operation:$path@$calls"] = failure
    }

    fun pretend(path: String, kind: FileKind) {
        kinds[path] = kind
    }

    fun grow(path: String, after: Int) {
        growth[path] = after.toLong()
    }

    private fun failureOf(operation: String, path: RelativePath): FileFailure? = failures["$operation:$path"]

    private fun failed(operation: String, path: RelativePath): ProviderResult.Failure? =
        failureOf(operation, path)?.let { failure -> ProviderResult.Failure(failure) }

    override suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes> {
        val count = (statCounts[path.toString()] ?: 0) + 1
        statCounts[path.toString()] = count
        val failure = failureOf("attributes", path) ?: failures["attributes:$path@$count"]
        if (failure != null) return ProviderResult.Failure(failure)
        val result = memory.attributes(path)
        val kind = kinds[path.toString()]
        val grown = growth[path.toString()]?.takeIf { after -> count > after }
        return when (result) {
            is ProviderResult.Success -> ProviderResult.Success(adjusted(result.value, kind, grown))
            is ProviderResult.Failure -> result
        }
    }

    private fun adjusted(attributes: FileAttributes, kind: FileKind?, grown: Long?): FileAttributes = FileAttributes(
        kind = kind ?: attributes.kind,
        size = attributes.size + (grown?.let { 1L } ?: 0L),
        modifiedAt = attributes.modifiedAt,
    )

    override suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>> {
        val failure = failureOf("list", path)
        if (failure != null) return ProviderResult.Failure(failure)
        return when (val listed = memory.list(path)) {
            is ProviderResult.Success -> ProviderResult.Success(listed.value + extras[path.toString()].orEmpty())
            is ProviderResult.Failure -> listed
        }
    }

    override fun read(
        path: RelativePath,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> = failureOf("read", path)?.let { failure ->
        flowOf(ProviderResult.Failure(failure))
    } ?: memory.read(path = path, offset = offset, length = length, chunkSize = chunkSize)

    override suspend fun close() {
        memory.close()
    }

    override suspend fun write(
        path: RelativePath,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<FileAttributes> {
        val failure = failureOf("write", path)
        if (failure != null) return ProviderResult.Failure(failure)
        val written = memory.write(path = path, chunks = chunks, mode = mode, maxSize = maxSize)
        val isShrunk = failureOf("shrink", path) != null
        return when (written) {
            is ProviderResult.Success -> {
                ProviderResult.Success(
                    written.value.takeUnless { isShrunk }
                        ?: FileAttributes(FileKind.File, 0L, written.value.modifiedAt),
                )
            }

            is ProviderResult.Failure -> {
                written
            }
        }
    }

    override suspend fun createDirectory(path: RelativePath): ProviderResult<FileAttributes> =
        failed("createDirectory", path) ?: memory.createDirectory(path)

    override suspend fun delete(path: RelativePath): ProviderResult<Unit> =
        failed("delete", path) ?: memory.delete(path)

    override suspend fun move(
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes> = memory.move(source, target, isOverwriting)

    override suspend fun lock(path: RelativePath, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock> =
        memory.lock(path, isShared, timeout)

    override suspend fun permissions(path: RelativePath): ProviderResult<FilePermissions> = memory.permissions(path)

    override suspend fun setPermissions(path: RelativePath, permissions: FilePermissions): ProviderResult<Unit> =
        failed("setPermissions", path) ?: memory.setPermissions(path, permissions)

    override suspend fun owner(path: RelativePath): ProviderResult<FileOwner> = memory.owner(path)

    override suspend fun createSymbolicLink(link: RelativePath, target: String): ProviderResult<FileAttributes> =
        memory.createSymbolicLink(link, target)

    override suspend fun readLink(path: RelativePath): ProviderResult<String> = memory.readLink(path)
}
