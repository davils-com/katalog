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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.local.internal.host

import com.davils.katalog.local.LocalLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class LockTable(private val pollInterval: Duration, private val timeSource: TimeSource) : Releasable {
    private val guard = guard()
    private val entries = LinkedHashMap<NodeIdentity, LockEntry>()
    private val opening = LinkedHashSet<NodeIdentity>()
    private val spares = ArrayList<FileNode>()
    private var isClosed = false

    val size: Int get() = guard.locked { entries.size }

    suspend fun acquire(request: LockRequest): HostResult<HostLock> {
        val deadline = timeSource.markNow() + request.timeout
        return polled(request, deadline)
    }

    override fun close() {
        guard.locked {
            isClosed = true
            entries.values.forEach { entry -> released(entry) }
            entries.clear()
            spares.forEach { file -> file.close() }
            spares.clear()
        }
    }

    private tailrec suspend fun polled(request: LockRequest, deadline: TimeMark): HostResult<HostLock> {
        val attempt = attempt(request)
        val isWaiting = attempt is Attempt.Retry && deadline.hasNotPassedNow()
        if (!isWaiting) return attempt.resultOrTimeout()
        delay(pollInterval)
        return polled(request, deadline)
    }

    private fun attempt(request: LockRequest): Attempt =
        when (val known = request.disk.attributes(request.parent, request.name)) {
            is HostResult.Ok -> lockKnown(request, known.value)
            is HostResult.Failed -> created(request, known.failure)
        }

    private fun created(request: LockRequest, failure: HostFailure): Attempt {
        val isCreating = failure == HostFailure.NotFound && request.isCreating
        val refusal = failure.takeIf { !isCreating } ?: createdRefusal(request)
        if (refusal != null) return Attempt.Done(refusal.failed())
        return attempt(request.copy(isCreating = false))
    }

    private fun createdRefusal(request: LockRequest): HostFailure? {
        val made = request.disk.openFile(
            parent = request.parent,
            name = request.name,
            mode = OpenMode.CreateNew,
            isOwnerOnly = request.isOwnerOnly,
        )
        made.valueOrNull()?.close()
        return made.failureOrNull().takeIf { cause -> cause != HostFailure.AlreadyExists }
    }

    private fun lockKnown(request: LockRequest, attributes: NodeAttributes): Attempt {
        val refusal = kindRefusal(attributes.kind)
        if (refusal != null) return Attempt.Done(refusal.failed())
        return identified(request, attributes.identity)
    }

    private fun identified(request: LockRequest, identity: NodeIdentity?): Attempt {
        if (identity == null) return Attempt.Done(HostFailure.Unsupported.failed())
        return guard.locked { claimed(identity, request.mode) } ?: opened(request, identity)
    }

    private fun kindRefusal(kind: NodeKind): HostFailure? = when (kind) {
        NodeKind.File -> null
        NodeKind.Directory -> HostFailure.IsDirectory
        NodeKind.SymbolicLink, NodeKind.Other -> HostFailure.WrongKind
    }

    private fun claimed(identity: NodeIdentity, mode: LockMode): Attempt? {
        val entry = entries[identity]
        val isFull = entries.size + opening.size >= LocalLimits.MAX_LOCKS
        val attempt = closedAttempt()
            ?: Attempt.Retry.takeIf { identity in opening }
            ?: entry?.let { held -> sharedWith(held, mode) }
            ?: Attempt.Done(HostFailure.Limit.failed()).takeIf { isFull }
        if (attempt == null) opening.add(identity)
        return attempt
    }

    private fun sharedWith(entry: LockEntry, mode: LockMode): Attempt {
        val isShared = entry.mode == LockMode.Shared && mode == LockMode.Shared
        if (!isShared) return Attempt.Retry
        entry.join()
        return Attempt.Done(HostResult.Ok(lockOf(entry)))
    }

    private fun lockOf(entry: LockEntry): HostLock = HostLock(entry.mode) { release(entry) }

    private fun opened(request: LockRequest, identity: NodeIdentity): Attempt {
        val attempt = lockedNew(request, identity)
        guard.locked { opening.remove(identity) }
        return attempt
    }

    private fun closedAttempt(): Attempt? = Attempt.Done(HostFailure.Closed.failed()).takeIf { isClosed }

    private fun lockedNew(request: LockRequest, identity: NodeIdentity): Attempt = when (val file = opened(request)) {
        is HostResult.Ok -> verified(request, identity, file.value)
        is HostResult.Failed -> Attempt.Done(file)
    }

    private fun verified(request: LockRequest, identity: NodeIdentity, file: FileNode): Attempt {
        val actual = file.identity() ?: request.disk
            .attributes(request.parent, request.name)
            .valueOrNull()
            ?.identity
        if (actual != identity) return parked(file, actual)
        return when (val held = file.tryLock(isShared = request.mode == LockMode.Shared)) {
            is HostResult.Ok -> held.value?.let { lock ->
                installed(identity = identity, file = file, lock = lock, mode = request.mode)
            } ?: closed(file)

            is HostResult.Failed -> closed(file, Attempt.Done(held))
        }
    }

    private fun opened(request: LockRequest): HostResult<FileNode> = request.disk.openFile(
        parent = request.parent,
        name = request.name,
        mode = OpenMode.ReadWrite,
        isOwnerOnly = request.isOwnerOnly,
    )

    private fun closed(file: FileNode, attempt: Attempt = Attempt.Retry): Attempt {
        file.close()
        return attempt
    }

    private fun parked(file: FileNode, actual: NodeIdentity?): Attempt = guard.locked {
        val inUse: Set<NodeIdentity?> = entries.keys + opening
        val isKept = actual in inUse && spares.size < LocalLimits.MAX_LOCKS
        if (isKept) spares.add(file)
        if (!isKept) file.close()
        Attempt.Retry
    }

    private fun installed(identity: NodeIdentity, file: FileNode, lock: HeldLock, mode: LockMode): Attempt =
        guard.locked {
            val entry = LockEntry(identity = identity, file = file, held = lock, mode = mode)
            if (isClosed) released(entry)
            if (!isClosed) entries[identity] = entry
            closedAttempt() ?: Attempt.Done(HostResult.Ok(lockOf(entry)))
        }

    private fun release(entry: LockEntry): HostFailure? = guard.locked {
        val isLast = entry.leave() && entries[entry.identity] === entry
        if (isLast) entries.remove(entry.identity)
        entry.takeIf { isLast }?.let { last -> released(last) }
    }

    private fun released(entry: LockEntry): HostFailure? {
        val unlocked = entry.held.release()
        entry.file.close()
        return unlocked.failureOrNull()
    }

    private sealed interface Attempt {
        fun resultOrTimeout(): HostResult<HostLock>

        object Retry : Attempt {
            override fun resultOrTimeout(): HostResult<HostLock> = HostFailure.Timeout.failed()
        }

        class Done(val result: HostResult<HostLock>) : Attempt {
            override fun resultOrTimeout(): HostResult<HostLock> = result
        }
    }
}
