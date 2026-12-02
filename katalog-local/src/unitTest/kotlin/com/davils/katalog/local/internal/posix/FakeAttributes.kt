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

package com.davils.katalog.local.internal.posix

import com.davils.katalog.local.internal.host.NodeKind
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime

internal const val SIZE: Long = 3
internal const val MODIFIED: Long = 1_700_000_000_000

internal class FakeAttributes(
    private val kind: NodeKind,
    private val key: Any? = "(dev=1,ino=2)",
) : BasicFileAttributes {
    override fun lastModifiedTime(): FileTime = FileTime.fromMillis(MODIFIED)

    override fun lastAccessTime(): FileTime = FileTime.fromMillis(0)

    override fun creationTime(): FileTime = FileTime.fromMillis(0)

    override fun isRegularFile(): Boolean = kind == NodeKind.File

    override fun isDirectory(): Boolean = kind == NodeKind.Directory

    override fun isSymbolicLink(): Boolean = kind == NodeKind.SymbolicLink

    override fun isOther(): Boolean = kind == NodeKind.Other

    override fun size(): Long = SIZE

    override fun fileKey(): Any? = key
}
