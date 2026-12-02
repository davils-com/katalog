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

import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.katalog.local.internal.host.NodeKind

internal class WindowsStat(val attributes: Int, val reparseTag: Int, val size: Long, val modifiedMillis: Long) {
    val isReadOnly: Boolean get() = attributes and WindowsConstants.ATTRIBUTE_READONLY != 0

    val isDirectory: Boolean get() = attributes and WindowsConstants.ATTRIBUTE_DIRECTORY != 0

    val isLink: Boolean
        get() = attributes and WindowsConstants.ATTRIBUTE_REPARSE_POINT != 0 &&
            reparseTag and WindowsConstants.TAG_NAME_SURROGATE != 0

    val kind: NodeKind
        get() = NodeKind.SymbolicLink.takeIf { isLink } ?: NodeKind.Directory.takeIf { isDirectory } ?: NodeKind.File

    fun toAttributes(identity: NodeIdentity?): NodeAttributes = NodeAttributes(
        kind = kind,
        size = size,
        modifiedMillis = modifiedMillis,
        permissions = permissions(),
        identity = identity,
    )

    fun withReadOnly(isReadOnly: Boolean): Int = when (isReadOnly) {
        true -> attributes or WindowsConstants.ATTRIBUTE_READONLY
        false -> attributes and WindowsConstants.ATTRIBUTE_READONLY.inv()
    }

    private fun permissions(): Set<HostPermission> {
        val granted = listOfNotNull(
            HostPermission.OwnerRead,
            HostPermission.OwnerWrite.takeIf { !isReadOnly },
            HostPermission.OwnerExecute.takeIf { isDirectory },
        )
        return granted.toSet()
    }
}
