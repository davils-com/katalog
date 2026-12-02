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

package com.davils.katalog.local.internal.host

import com.davils.katalog.local.Durability
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

internal class StagedWrite(
    private val disk: DiskApi,
    private val target: Located,
    private val stagingName: String,
    private val file: FileNode,
    private val settings: Settings,
    private val onFinish: (StagedWrite) -> Unit,
) : Releasable {
    private val finished = AtomicBoolean(false)
    private var written: Long = 0

    val size: Long get() = written

    fun write(source: ByteBuffer): HostResult<Unit> {
        val refusal = HostFailure.Closed.takeIf { finished.get() }
            ?: HostFailure.TooLarge.takeIf { written + source.remaining() > settings.maxBytes }
        if (refusal != null) return refusal.failed()
        return writeAll(source)
    }

    fun write(bytes: ByteArray): HostResult<Unit> = write(ByteBuffer.wrap(bytes))

    fun commit(): HostResult<Unit> {
        if (!finished.compareAndSet(false, true)) return HostFailure.Closed.failed()
        val outcome = committed()
        file.close()
        if (outcome is HostResult.Failed) disk.delete(target.directory, stagingName, NodeKind.File)
        if (outcome is HostResult.Failed) released(disk, target, settings.claim)
        target.close()
        onFinish(this)
        return outcome
    }

    override fun close() {
        if (!finished.compareAndSet(false, true)) return
        file.close()
        disk.delete(target.directory, stagingName, NodeKind.File)
        released(disk, target, settings.claim)
        target.close()
        onFinish(this)
    }

    private tailrec fun writeAll(source: ByteBuffer): HostResult<Unit> {
        if (!source.hasRemaining()) return done
        return when (val wrote = file.write(written, source)) {
            is HostResult.Ok -> {
                written += wrote.value
                writeAll(source)
            }

            is HostResult.Failed -> {
                wrote
            }
        }
    }

    private fun committed(): HostResult<Unit> {
        val directory = target.directory
        val flushed = file.force().then { disk.setPermissions(directory, stagingName, settings.permissions) }
        val checked = flushed.then { replaceable(disk.attributes(directory, target.name)) }
        val renamed = checked.then {
            disk.rename(
                parent = directory,
                name = stagingName,
                target = directory,
                targetName = target.name,
            )
        }
        return renamed.then { synced(directory) }
    }

    private fun synced(directory: DirectoryNode): HostResult<Unit> {
        if (settings.durability == Durability.Fast) return done
        return directory.sync()
    }

    internal data class Settings(
        val permissions: Set<HostPermission>,
        val durability: Durability,
        val maxBytes: Long,
        val claim: Claim? = null,
    )

    internal data class Claim(val identity: NodeIdentity?)

    companion object {
        fun released(disk: DiskApi, target: Located, claim: Claim?) {
            val identity = claim?.identity ?: return
            val found = disk.attributes(target.directory, target.name).valueOrNull()
            if (found?.identity == identity) disk.delete(target.directory, target.name, NodeKind.File)
        }

        fun replaceable(existing: HostResult<NodeAttributes>): HostResult<Unit> = when (existing) {
            is HostResult.Ok -> refused(kindRefusal(existing.value.kind))
            is HostResult.Failed -> done.takeIf { existing.failure == HostFailure.NotFound } ?: existing
        }

        private fun refused(refusal: HostFailure?): HostResult<Unit> {
            if (refusal == null) return done
            return refusal.failed()
        }

        private fun kindRefusal(kind: NodeKind): HostFailure? = when (kind) {
            NodeKind.File -> null
            NodeKind.Directory -> HostFailure.IsDirectory
            NodeKind.SymbolicLink, NodeKind.Other -> HostFailure.WrongKind
        }
    }
}
