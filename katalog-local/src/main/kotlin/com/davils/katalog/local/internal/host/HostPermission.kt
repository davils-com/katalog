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

package com.davils.katalog.local.internal.host

internal enum class HostPermission {
    OwnerRead,
    OwnerWrite,
    OwnerExecute,
    GroupRead,
    GroupWrite,
    GroupExecute,
    OthersRead,
    OthersWrite,
    OthersExecute,
    ;

    companion object {
        val ownerOnlyFile: Set<HostPermission> = setOf(OwnerRead, OwnerWrite)
        val ownerOnlyDirectory: Set<HostPermission> = setOf(OwnerRead, OwnerWrite, OwnerExecute)
        val sharedFile: Set<HostPermission> = setOf(OwnerRead, OwnerWrite, GroupRead, OthersRead)
        val sharedDirectory: Set<HostPermission> =
            setOf(OwnerRead, OwnerWrite, OwnerExecute, GroupRead, GroupExecute, OthersRead, OthersExecute)

        fun file(isOwnerOnly: Boolean): Set<HostPermission> = ownerOnlyFile.takeIf { isOwnerOnly } ?: sharedFile

        fun directory(isOwnerOnly: Boolean): Set<HostPermission> =
            ownerOnlyDirectory.takeIf { isOwnerOnly } ?: sharedDirectory
    }
}
