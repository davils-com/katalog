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

package com.davils.katalog.archive.internal.name

import com.davils.katalog.archive.internal.zip.ZipEntry

internal class ArchiveNode(
    val id: Int,
    val parent: Int,
    val name: String,
    val isDirectory: Boolean,
) {
    private val members: MutableList<ArchiveNode> = mutableListOf()

    var entry: ZipEntry? = null
        private set

    val children: List<ArchiveNode> get() = members.sortedBy(ArchiveNode::name)

    fun adopt(child: ArchiveNode) {
        members += child
    }

    fun attach(found: ZipEntry) {
        entry = found
    }
}
