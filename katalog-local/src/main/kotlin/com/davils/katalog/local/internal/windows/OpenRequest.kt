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

package com.davils.katalog.local.internal.windows

internal data class OpenRequest(val access: Int, val disposition: Int, val options: Int, val objectAttributes: Int) {
    val flags: Int get() = disposition or (objectAttributes shl OBJECT_ATTRIBUTES_SHIFT)

    private companion object {
        const val OBJECT_ATTRIBUTES_SHIFT: Int = 8
    }
}
