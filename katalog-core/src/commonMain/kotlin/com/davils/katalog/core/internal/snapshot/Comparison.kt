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

package com.davils.katalog.core.internal.snapshot

import com.davils.katalog.core.file.FileAttributes

internal object Comparison {
    fun hasSameContent(previous: FileAttributes, current: FileAttributes): Boolean {
        if (previous.kind != current.kind) return false
        return previous.isDirectory || contentOf(previous) == contentOf(current)
    }

    private fun contentOf(attributes: FileAttributes): List<Any> = listOf(attributes.size, attributes.modifiedAt)

    private fun detailsOf(attributes: FileAttributes): List<Any?> = listOf(
        attributes.createdAt,
        attributes.permissions,
        attributes.isHidden,
        attributes.isReadOnly,
        attributes.linkTarget,
    )

    fun change(previous: FileAttributes, current: FileAttributes): RecordedChange {
        if (!hasSameContent(previous, current)) return RecordedChange.ContentChanged
        val isSame = detailsOf(previous) == detailsOf(current)
        return RecordedChange.Unchanged.takeIf { isSame } ?: RecordedChange.AttributesChanged
    }
}
