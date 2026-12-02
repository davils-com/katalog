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

package com.davils.katalog.local.internal.windows.fixture

internal sealed class WindowsNode(val id: Long) {
    var parent: Directory? = null
    var name: String = ""
    var isReadOnly: Boolean = false

    class Directory(id: Long) : WindowsNode(id) {
        val children: LinkedHashMap<String, WindowsNode> = LinkedHashMap()
    }

    class File(id: Long) : WindowsNode(id) {
        var content: ByteArray = ByteArray(0)
        var isLocked: Boolean = false
        var isHeldElsewhere: Boolean = false
    }

    class Link(id: Long, val target: String, val tag: Int) : WindowsNode(id)
}
