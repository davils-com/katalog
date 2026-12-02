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

package com.davils.katalog.core.internal.snapshot

internal object NodeFlags {
    const val LOADED: Int = 1
    const val MOUNT_ROOT: Int = 2
    const val LAYER_ROOT: Int = 4
    const val REFERENCED: Int = 8
    const val IGNORED: Int = 16

    fun has(flags: Int, flag: Int): Boolean = flags and flag != 0
}
