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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.append.AppenderConfiguration
import com.davils.katalog.core.append.Rotation
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.failureOrNull
import com.davils.katalog.core.file.flatMap
import com.davils.katalog.core.internal.append.AppendSession
import com.davils.katalog.core.internal.append.AppendTarget
import com.davils.katalog.core.internal.append.LineText
import com.davils.katalog.core.internal.append.Rotating
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.internal.telemetry.OperationName
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.AppendableProvider
import com.davils.katalog.core.provider.MovableProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.failureOrNull
import com.davils.katalog.core.provider.map
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class Appends(
    val operations: Operations,
    val changes: Changes,
    val telemetry: FileSystemTelemetry,
    val scope: CoroutineScope,
) {
    private val lock: Guard = guard()
    private val sessions: MutableList<AppendSession> = mutableListOf()
    private var isClosing: Boolean = false

    suspend fun open(path: Path, configuration: AppenderConfiguration): FileResult<AppendSession> {
        val rotation = configuration.rotation
        val refusal = rotation?.let { found -> rotationRefusal(path, found) }
        if (refusal != null) return refusal
        val opened = operations.perform(
            path = path,
            name = OperationName.OpenAppender,
            operation = FileOperation.Write,
        ) { target ->
            openedAt(target, rotation)
        }
        return opened.flatMap { found -> registered(path, configuration, found) }
    }

    fun forget(session: AppendSession) {
        lock.locked { sessions.remove(session) }
    }

    suspend fun closeOn(mount: AttachedMount): List<Pair<AppendSession, FileFailure>> {
        val closing = lock.locked { sessions.filter { session -> session.isOn(mount) } }
        return closed(closing)
    }

    suspend fun closeAll(): List<Pair<AppendSession, FileFailure>> {
        val closing = lock.locked {
            isClosing = true
            sessions.toList()
        }
        return closed(closing)
    }

    fun logged(failures: List<Pair<AppendSession, FileFailure>>) {
        failures.forEach { [session, failure] ->
            telemetry.log.appends.closeFailed(session.path.scheme, session.mount.notes, failure)
        }
    }

    private suspend fun closed(closing: List<AppendSession>): List<Pair<AppendSession, FileFailure>> =
        withContext(NonCancellable) {
            closing.mapNotNull { session ->
                val failure = session.close().failureOrNull()
                failure?.let { found -> session to found.failure }
            }
        }

    private suspend fun registered(
        path: Path,
        configuration: AppenderConfiguration,
        opened: Opened,
    ): FileResult<AppendSession> {
        val session = AppendSession(
            path = path,
            configuration = configuration,
            mount = opened.mount,
            appends = this,
            file = opened.target,
        )
        val isRegistered = lock.locked {
            val isOpen = !isClosing
            if (isOpen) sessions += session
            isOpen
        }
        if (isRegistered) return FileResult.Success(session)
        session.close()
        return FileResult.Failure(path, FileFailure.Unavailable(CLOSED))
    }

    private suspend fun openedAt(target: Target, rotation: Rotation?): ProviderResult<Opened> =
        target.capable(FileOperation.Write) { provider: AppendableProvider ->
            val rotating = rotatingOf(rotation, target.provider as? MovableProvider)
            when (rotation != null && rotating == null) {
                true -> {
                    unsupported(FileOperation.Move)
                }

                false -> {
                    provider.openAppend(target.relative).map { channel ->
                        Opened(target.mount, AppendTarget(provider, rotating, channel))
                    }
                }
            }
        }

    private fun rotatingOf(rotation: Rotation?, movable: MovableProvider?): Rotating? {
        if (rotation == null || movable == null) return null
        return Rotating(rotation, movable)
    }

    private suspend fun rotationRefusal(path: Path, rotation: Rotation): FileResult.Failure? {
        if (path.name == null) return FileResult.Failure(path, FileFailure.Unsupported(FileOperation.Write))
        val names = LineText.rotated(path, rotation.keep)
        val checks = names.map { name -> name to FileOperation.Move } + (names.last() to FileOperation.Delete)
        return checks.firstNotNullOfOrNull { [name, operation] -> refusalOf(name, operation) }
    }

    private suspend fun refusalOf(path: Path, operation: FileOperation): FileResult.Failure? {
        val failure = operations.located(path, operation).failureOrNull()
        return failure?.let { found -> FileResult.Failure(path, found) }
    }

    private class Opened(val mount: AttachedMount, val target: AppendTarget)
}
