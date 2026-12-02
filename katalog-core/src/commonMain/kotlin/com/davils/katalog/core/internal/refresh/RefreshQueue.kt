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

package com.davils.katalog.core.internal.refresh

import com.davils.katalog.core.path.Path

internal class RefreshQueue {
    private val pending: LinkedHashMap<Path, RefreshRequest> = LinkedHashMap()

    fun merge(request: RefreshRequest) {
        val covering = pending.values.firstOrNull { candidate -> candidate.covers(request) }
        if (covering != null) {
            pending[covering.path] = covering.absorb(request)
            return
        }
        val covered = pending.values.filter { candidate -> request.covers(candidate) }
        covered.forEach { candidate -> pending.remove(candidate.path) }
        val merged = covered.fold(request) { joined, candidate -> joined.absorb(candidate) }
        pending[request.path] = merged
    }

    fun takeAll(): List<RefreshRequest> {
        val taken = pending.values.toList()
        pending.clear()
        return taken
    }
}
