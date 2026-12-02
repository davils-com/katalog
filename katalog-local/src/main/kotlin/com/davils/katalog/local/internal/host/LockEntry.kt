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

internal class LockEntry(val identity: NodeIdentity, val file: FileNode, val held: HeldLock, val mode: LockMode) {
    private var holders: Int = 1

    fun join() {
        holders += 1
    }

    fun leave(): Boolean {
        holders -= 1
        return holders == 0
    }
}
