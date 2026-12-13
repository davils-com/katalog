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

package com.davils.katalog.files.internal.jdk

import java.nio.file.attribute.FileTime
import java.nio.file.attribute.GroupPrincipal
import java.nio.file.attribute.PosixFileAttributes
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.UserPrincipal

internal class PosixFacts(
    private val key: Any? = null,
    private val owner: String? = null,
    private val group: String? = null,
) : PosixFileAttributes {
    override fun lastModifiedTime(): FileTime = EPOCH

    override fun lastAccessTime(): FileTime = EPOCH

    override fun creationTime(): FileTime = EPOCH

    override fun isRegularFile(): Boolean = true

    override fun isDirectory(): Boolean = false

    override fun isSymbolicLink(): Boolean = false

    override fun isOther(): Boolean = false

    override fun size(): Long = 0

    override fun fileKey(): Any? = key

    override fun owner(): UserPrincipal? = owner?.let { name -> UserPrincipal { name } }

    override fun group(): GroupPrincipal? = group?.let { name -> GroupPrincipal { name } }

    override fun permissions(): Set<PosixFilePermission> = setOf(PosixFilePermission.OWNER_READ)

    private companion object {
        val EPOCH: FileTime = FileTime.fromMillis(0)
    }
}
