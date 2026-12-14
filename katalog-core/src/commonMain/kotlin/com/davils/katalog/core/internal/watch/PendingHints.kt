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

package com.davils.katalog.core.internal.watch

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.internal.refresh.RefreshRequest
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint

internal class PendingHints(
    private val root: Path,
    private val maxDepth: Int,
    private val maxPending: Int,
    private val onDropped: () -> Unit = {},
    private val onBacklog: () -> Unit = {},
) {
    private val pending: LinkedHashMap<RelativePath, Boolean> = LinkedHashMap()

    fun fold(hint: ProviderHint) {
        when (hint) {
            is ProviderHint.Touched -> {
                touch(hint.path, isRecursive = false)
            }

            is ProviderHint.Resync -> {
                touch(hint.path, hint.isRecursive)
            }

            is ProviderHint.Moved -> {
                touch(hint.from.parentOrRoot, isRecursive = false)
                touch(hint.to.parentOrRoot, isRecursive = false)
            }
        }
    }

    fun overflowed() {
        pending.clear()
        pending[RelativePath.EMPTY] = true
        onBacklog()
    }

    fun drain(): List<RefreshRequest> {
        val requests = pending.mapNotNull { [path, isRecursive] -> requestOf(path, isRecursive) }
        pending.clear()
        return requests
    }

    private fun touch(path: RelativePath, isRecursive: Boolean) {
        val isCovered = pending.any { [known, isKnownRecursive] -> isKnownRecursive && path.startsWith(known) }
        if (isCovered) return
        if (isRecursive) pending.keys.removeAll { known -> known.startsWith(path) }
        pending[path] = isRecursive || pending[path] == true
        if (pending.size > maxPending) overflowed()
    }

    private fun requestOf(path: RelativePath, isRecursive: Boolean): RefreshRequest? {
        val target = root.resolveOrNull(path.toString())
        if (target == null) {
            onDropped()
            return null
        }
        return RefreshRequest(
            path = target,
            isRecursive = isRecursive,
            maxDepth = maxDepth.takeIf { isRecursive } ?: 0,
            origin = ChangeOrigin.Resynchronization.takeIf { isRecursive } ?: ChangeOrigin.External,
        )
    }
}
