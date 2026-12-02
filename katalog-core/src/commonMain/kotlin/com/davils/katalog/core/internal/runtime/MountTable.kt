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

import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.Scheme
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard

internal class MountTable {
    private val lock: Guard = guard()
    private val mounts: MutableMap<Scheme, AttachedMount> = mutableMapOf()
    private val reserved: MutableSet<Scheme> = mutableSetOf()

    val all: List<AttachedMount> get() = lock.locked { mounts.values.sortedBy { mount -> mount.scheme.value } }

    operator fun get(scheme: Scheme): AttachedMount? = lock.locked { mounts[scheme] }

    fun reserve(scheme: Scheme): Boolean = lock.locked {
        val isFree =
            scheme !in mounts && scheme !in reserved && mounts.size + reserved.size < FileSystemLimits.MAX_MOUNTS
        if (isFree) reserved += scheme
        isFree
    }

    fun attach(mount: AttachedMount) {
        lock.locked {
            reserved -= mount.scheme
            mounts[mount.scheme] = mount
        }
    }

    fun release(scheme: Scheme) {
        lock.locked { reserved -= scheme }
    }

    fun detach(scheme: Scheme): AttachedMount? = lock.locked { mounts.remove(scheme) }

    fun detachAll(): List<AttachedMount> = lock.locked {
        val all = mounts.values.toList()
        mounts.clear()
        all
    }
}
