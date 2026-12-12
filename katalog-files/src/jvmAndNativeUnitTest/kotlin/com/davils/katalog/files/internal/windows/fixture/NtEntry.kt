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

import com.davils.katalog.files.internal.windows.NtConstants
import com.davils.katalog.files.internal.windows.NtErrors
import com.davils.katalog.files.internal.windows.NtRequest

private const val WRITING: Int = NtConstants.FILE_WRITE_DATA or NtConstants.FILE_APPEND_DATA

internal class NtEntry(
    private val tree: NtTree,
    private val directory: NtNode.Directory,
    private val opened: NtNode.Opened?,
) {
    fun entered(name: String, request: NtRequest, descriptor: String): Long {
        val isSelf = name.isEmpty()
        val existing = directory.takeIf { isSelf } ?: directory.children[name]
        val isLinkOpened = request.options and NtConstants.FILE_OPEN_REPARSE_POINT != 0
        val link = (existing as? NtNode.Link)?.takeUnless { isLinkOpened }
        val node = existing.takeIf { link == null } ?: link?.let { found -> tree.resolved(found, directory, hops = 0) }
        val isDirectoryWanted = request.options and NtConstants.FILE_DIRECTORY_FILE != 0
        val refusal = refusalOf(existing = existing, link = link, node = node, request = request)
        if (refusal != null) return refusal
        val entry = node ?: created(name, isDirectoryWanted, descriptor)
        return handled(node = entry, isSelf = isSelf, name = name, access = request.access)
    }

    private fun refusalOf(existing: NtNode?, link: NtNode.Link?, node: NtNode?, request: NtRequest): Long? {
        val isDontReparse = request.objectAttributes and NtConstants.OBJ_DONT_REPARSE != 0
        val isDirectoryWanted = request.options and NtConstants.FILE_DIRECTORY_FILE != 0
        val isFileWanted = request.options and NtConstants.FILE_NON_DIRECTORY_FILE != 0
        val isDirectoryLike = node is NtNode.Directory || (node as? NtNode.Link)?.isDirectory == true
        val isMissing = node == null && (request.disposition == NtConstants.FILE_OPEN || link != null)
        return tree.refused(
            NtErrors.ERROR_REPARSE_POINT_ENCOUNTERED to (link != null && isDontReparse),
            NtErrors.ERROR_FILE_NOT_FOUND to isMissing,
            NtErrors.ERROR_FILE_EXISTS to (existing != null && request.disposition == NtConstants.FILE_CREATE),
            NtErrors.ERROR_DIRECTORY to (node != null && isDirectoryWanted && !isDirectoryLike),
            NtErrors.ERROR_DIRECTORY_NOT_SUPPORTED to (node != null && isFileWanted && isDirectoryLike),
            NtErrors.ERROR_ACCESS_DENIED to (node != null && isDenied(node, request.access)),
        )
    }

    private fun handled(node: NtNode, isSelf: Boolean, name: String, access: Int): Long {
        val parent = opened?.parent.takeIf { isSelf } ?: directory.takeUnless { isSelf }
        val entryName = opened?.name.orEmpty().takeIf { isSelf } ?: name
        return tree.handleOf(node = node, parent = parent, name = entryName, access = access)
    }

    private fun created(name: String, isDirectory: Boolean, descriptor: String): NtNode {
        val node = tree.created(parent = directory, name = name, isDirectory = isDirectory)
        node.descriptor = descriptor
        return node
    }

    private fun isDenied(node: NtNode, access: Int): Boolean {
        val isReadOnly = node is NtNode.File && node.attributes and NtConstants.ATTRIBUTE_READONLY != 0
        val isDeniedExplicitly = node.deniedAccess and access != 0
        val isWriting = access and WRITING != 0
        val isWriteRefused = isReadOnly && isWriting
        return isDeniedExplicitly || isWriteRefused
    }
}
