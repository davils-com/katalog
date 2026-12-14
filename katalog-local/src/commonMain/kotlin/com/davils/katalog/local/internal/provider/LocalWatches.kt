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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.files.Change
import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FileException
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.NativeUse
import com.davils.katalog.local.WatcherPreference
import com.davils.katalog.local.internal.disk.ProviderFailures
import com.davils.katalog.local.internal.log.LocalLog
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

private const val OWN_HINTS: Int = 256

internal class LocalWatches(
    private val platform: LocalPlatform,
    private val preference: WatcherPreference,
    private val context: CoroutineContext,
    private val log: LocalLog,
) {
    private val own = MutableSharedFlow<ProviderHint>(
        extraBufferCapacity = OWN_HINTS,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val whole: RelativePath = RelativePath.EMPTY

    fun hint(hint: ProviderHint) {
        own.tryEmit(hint)
    }

    fun start(root: DiskDirectory): ProviderResult<Flow<ProviderHint>> {
        val watching = try {
            watchingDisk(root.disk)
        } catch (failure: FileException) {
            log.watcherRefused(WatcherKind.Jdk, failure.error)
            return ProviderFailures.failed(FileFailure.Unavailable(ProviderFailures.NO_WATCH))
        }
        val kind = WatcherSelection.kindOf(preference, watching?.let(platform.isNativeWatch) == true)
        if (kind == WatcherKind.Polling) log.watcherFallback(platform.system)
        val watched = watching?.directory(root.path)
        return ProviderResult.Success(flowOf(kind, watched))
    }

    private fun watchingDisk(disk: Disk): Disk? = when (preference) {
        WatcherPreference.Disabled -> null
        WatcherPreference.Native -> disk
        WatcherPreference.Jdk -> platform.diskOf(context, NativeUse.Never)
    }

    private fun flowOf(kind: WatcherKind, watched: DiskDirectory?): Flow<ProviderHint> = flow {
        coroutineScope {
            val hints = Channel<ProviderHint>(capacity = OWN_HINTS, onBufferOverflow = BufferOverflow.DROP_OLDEST)
            launch(start = CoroutineStart.UNDISPATCHED) { own.collect { hint -> hints.trySend(hint) } }
            if (watched != null) launch { forwarded(kind, watched, hints) }
            try {
                if (watched != null) log.watcherOpened(kind)
                for (hint in hints) emit(hint)
            } finally {
                coroutineContext.cancelChildren()
            }
        }
    }

    private suspend fun forwarded(kind: WatcherKind, watched: DiskDirectory, hints: SendChannel<ProviderHint>) {
        try {
            platform.changesOf(watched).collect { change ->
                hintsOf(change, watched.path).forEach { hint -> hints.send(hint) }
            }
        } catch (failure: FileException) {
            log.watcherStopped(kind, failure.error)
            throw failure
        }
        log.watcherEnded(kind)
        hints.close()
    }

    private fun hintsOf(change: Change, root: FilePath): List<ProviderHint> = when (change) {
        is Change.Overflow -> listOf(ProviderHint.Resync(whole, isRecursive = true))
        is Change.Moved -> listOfNotNull(touchedOf(change.from, root), touchedOf(change.path, root))
        is Change.Created, is Change.Modified, is Change.Deleted -> listOfNotNull(touchedOf(change.path, root))
    }

    private fun touchedOf(path: FilePath, root: FilePath): ProviderHint? {
        val names = path.names.drop(root.names.size)
        val relative = RelativePath.parseOrNull(names.joinToString(separator = "/")) ?: whole
        val name = relative.name ?: return ProviderHint.Resync(whole, isRecursive = true)
        return ProviderHint.Touched(relative).takeIf { !ReservedNames.isStaging(name) }
    }
}
