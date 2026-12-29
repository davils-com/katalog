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

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PosixPermission

internal class Alteration(
    val attributes: (String, Raw<FileAttributes>) -> Raw<FileAttributes> = { _, found -> found },
    val readSymbolicLink: (String, Raw<String>) -> Raw<String> = { _, read -> read },
    val names: (() -> Raw<List<String>>) -> Raw<List<String>> = { listed -> listed() },
    val rename: (String, () -> Raw<Unit>) -> Raw<Unit> = { _, renamed -> renamed() },
    val delete: (String, () -> Raw<Unit>) -> Raw<Unit> = { _, deleted -> deleted() },
    val sync: (() -> Raw<Unit>) -> Raw<Unit> = { synced -> synced() },
    val setPermissions: (String, Set<PosixPermission>, () -> Raw<Unit>) -> Raw<Unit> = { _, _, changed -> changed() },
    val sameFile: (FilePath, FilePath, () -> Raw<Boolean>) -> Raw<Boolean> = { _, _, asked -> asked() },
    val isReplacingOpenFiles: Boolean = true,
)
