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

import com.davils.katalog.core.file.FileLock
import com.davils.katalog.core.internal.log.LogNotes
import com.davils.katalog.core.internal.log.MountLog
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.ProviderLock
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.text.SafeText

internal class MountLock(
    override val path: Path,
    private val lock: ProviderLock,
    private val notes: LogNotes?,
    private val log: MountLog,
) : FileLock {
    override val isShared: Boolean get() = lock.isShared

    override val isHeld: Boolean get() = lock.isHeld

    override suspend fun release() {
        val failure = attempted { lock.release() }.exceptionOrNull()
        failure?.let { cause -> log.lockReleaseFailed(path.scheme, notes, cause) }
    }

    override fun toString(): String = "FileLock(${SafeText.quoted(
        path.toString(),
    )}, isShared=$isShared, isHeld=$isHeld)"
}
