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

package com.davils.katalog.core.internal.layer

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.provider.FileProvider

internal class Layer(val provider: FileProvider, private val attributes: FileAttributes, val parent: Lease?) {
    var leases: Int = 0
    var isEvicted: Boolean = false
    var isClosed: Boolean = false

    fun matches(current: FileAttributes): Boolean =
        listOf(current.size, current.modifiedAt) == listOf(attributes.size, attributes.modifiedAt)
}
