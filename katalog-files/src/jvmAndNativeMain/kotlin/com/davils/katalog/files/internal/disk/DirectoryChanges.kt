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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.PosixPermission

internal interface DirectoryChanges {
    fun createDirectory(name: String, permissions: Set<PosixPermission>?): Raw<Unit>

    fun createSymbolicLink(name: String, target: String): Raw<Unit>

    fun createLink(name: String, source: DirectoryHandle, sourceName: String): Raw<Unit>

    fun delete(name: String, isDirectory: Boolean): Raw<Unit>

    fun rename(name: String, target: DirectoryHandle, targetName: String, isReplacing: Boolean): Raw<Unit>
}
