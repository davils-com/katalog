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

package com.davils.katalog.files.internal.windows.fixture

private const val YEAR_2026_TICKS: Long = 134_116_416_000_000_000

internal sealed class NtNode(val id: Long) {
    var attributes: Int = 0
    var creation: Long = YEAR_2026_TICKS
    var lastAccess: Long = YEAR_2026_TICKS
    var lastWrite: Long = YEAR_2026_TICKS
    var descriptor: String = ""
    var links: Int = 1
    var deniedAccess: Int = 0
    var parent: Directory? = null
    var name: String = ""

    class Directory(id: Long) : NtNode(id) {
        val children: LinkedHashMap<String, NtNode> = LinkedHashMap()
    }

    class File(id: Long) : NtNode(id) {
        var content: ByteArray = ByteArray(0)
        var isHeldElsewhere: Boolean = false
        val locks: MutableList<Lock> = ArrayList()
    }

    class Link(id: Long, val target: String, val tag: Int, val isDirectory: Boolean) : NtNode(id)

    class Device(id: Long) : NtNode(id)

    class Lock(val handle: Long, val position: Long, val size: Long, val isExclusive: Boolean) {
        fun overlaps(start: Long, length: Long): Boolean {
            val end = position + minOf(a = size, b = Long.MAX_VALUE - position)
            val otherEnd = start + minOf(a = length, b = Long.MAX_VALUE - start)
            return position < otherEnd && start < end
        }
    }

    class Opened(var node: NtNode, val parent: Directory?, val name: String, val access: Int, var cursor: Int = 0) {
        fun allows(right: Int): Boolean = access and right != 0
    }
}
