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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.internal.layer.HostArchiveSource
import com.davils.katalog.core.internal.layer.LayerCache
import com.davils.katalog.core.internal.layer.Lease
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.ArchiveOpener
import com.davils.katalog.core.provider.ArchiveProvider
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.flatMap
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private val DECLINED: ProviderResult<FileProvider> = ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Read))

internal class Resolver(
    private val table: MountTable,
    private val layers: LayerCache,
    private val openers: List<ArchiveOpener>,
    private val streams: Streams,
    private val telemetry: FileSystemTelemetry,
) {
    suspend fun locate(path: Path): ProviderResult<Target> {
        val mount = table[path.scheme] ?: return ProviderResult.Failure(FileFailure.NotMounted)
        return path.archiveHost?.let { host -> locateIn(path, host) }
            ?: ProviderResult.Success(
                Target(mount = mount, provider = mount.provider, relative = path.outer, lease = null),
            )
    }

    suspend fun open(archive: Path, host: Target): ProviderResult<Lease> {
        val attributes = host.resilience.call { host.provider.attributes(host.relative) }
        val file = attributes.flatMap { found ->
            val wrongKind = FileFailure.WrongKind(expected = FileKind.File, actual = found.kind)
            ProviderResult.Success(found).takeIf { found.isFile } ?: ProviderResult.Failure(wrongKind)
        }
        return when (file) {
            is ProviderResult.Success -> {
                val attributes = file.value
                layers.acquire(path = archive, attributes = attributes, parent = host.lease) {
                    opened(archive, attributes, host)
                }
            }

            is ProviderResult.Failure -> {
                withContext(NonCancellable) { host.lease?.release() }
                file
            }
        }
    }

    private suspend fun locateIn(path: Path, host: Path): ProviderResult<Target> = when (val located = locate(host)) {
        is ProviderResult.Success -> layered(path, host, located.value)
        is ProviderResult.Failure -> located
    }

    private suspend fun layered(path: Path, host: Path, hostTarget: Target): ProviderResult<Target> =
        when (val lease = open(host, hostTarget)) {
            is ProviderResult.Success -> {
                ProviderResult.Success(
                    Target(
                        mount = hostTarget.mount,
                        provider = lease.value.provider,
                        relative = path.innermost,
                        lease = lease.value,
                    ),
                )
            }

            is ProviderResult.Failure -> {
                lease
            }
        }

    private suspend fun opened(archive: Path, attributes: FileAttributes, host: Target): ProviderResult<FileProvider> {
        val source = HostArchiveSource(archive, attributes, host.mount.limits.archive) { offset, length ->
            val unleased = Target(mount = host.mount, provider = host.provider, relative = host.relative, lease = null)
            streams.read(target = unleased, range = ByteRange(offset, length), budget = null, isAdmitted = false) { }
        }
        val opened = openers.firstNotNullOfOrNull { opener ->
            host.resilience.timed { opener.open(source) ?: DECLINED }.takeUnless { result -> result === DECLINED }
        }
        val provider = (opened as? ProviderResult.Success<*>)?.value as? ArchiveProvider
        telemetry.entriesSkipped(host.mount.scheme, provider?.skippedEntries ?: 0)
        return opened ?: ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Read))
    }
}
