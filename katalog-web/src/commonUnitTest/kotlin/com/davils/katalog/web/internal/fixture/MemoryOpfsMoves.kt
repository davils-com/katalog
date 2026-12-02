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

package com.davils.katalog.web.internal.fixture

import com.davils.katalog.web.internal.BrowserResult
import com.davils.katalog.web.internal.OpfsDirectory

internal suspend fun MemoryOpfs.moved(node: MemoryOpfsNode, target: OpfsDirectory, name: String): BrowserResult<Unit> =
    locked {
        val destination = (target as MemoryOpfsDirectory).node
        val existing = destination.children[name]
        val isBlocked = existing is MemoryOpfsNode.Directory || !node.isAttached
        val refusal = BrowserResult.UNAVAILABLE.takeUnless { isMoveSupported }
            ?: MemoryOpfs.NOT_FOUND.takeIf { isBlocked }
        refusal ?: BrowserResult.Ok(destination.attach(name, node))
    }
