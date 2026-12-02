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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.local.internal.windows.fixture

import com.davils.katalog.local.internal.windows.OpenRequest
import com.davils.katalog.local.internal.windows.ReparseRecords
import com.davils.katalog.local.internal.windows.WindowsConstants
import com.davils.katalog.local.internal.windows.WindowsFileApi
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer

private const val VOLUME: Long = 7
private const val NOT_FOUND: Long = 2
private const val PATH_NOT_FOUND: Long = 3
private const val INVALID_HANDLE: Long = 6
private const val FILE_EXISTS: Long = 80
private const val ALREADY_EXISTS: Long = 183
private const val NOT_EMPTY: Long = 145
private const val DIRECTORY: Long = 267
private const val IS_DIRECTORY: Long = 336
private const val CANT_ACCESS: Long = 1920
private const val NOT_REPARSE: Long = 4390
private const val NT_PREFIX: String = """\??\"""

internal class FakeWindowsFileApi(rootText: String = """\\?\C:\srv\katalog""") :
    WindowsTree(rootText),
    WindowsFileApi {
    private val handles = LinkedHashMap<Long, WindowsNode>()
    private val cursors = LinkedHashMap<Long, Int>()
    private val failures = LinkedHashMap<String, Long>()

    val descriptors: MutableList<String> = ArrayList()
    var isRefusingDontReparse: Boolean = false
    var pageSize: Int = Int.MAX_VALUE
    var finalPathOverride: String? = null
    var sid: String = "S-1-5-21-1-2-3-1001"
    var flushes: Int = 0
    val openHandles: Int get() = handles.size

    fun fail(operation: String, code: Long) {
        failures[operation] = code
    }

    override fun openRoot(path: ByteBuffer, length: Int): NativeResult = checked("openRoot") {
        val text = WindowsBuffers.text(path, length)
        NativeResult.failure(PATH_NOT_FOUND).takeIf { text != rootText } ?: handleOf(root)
    }

    override fun openBeneath(
        parent: Long,
        name: ByteBuffer,
        nameLength: Int,
        request: OpenRequest,
        descriptor: ByteBuffer,
        descriptorLength: Int,
    ): NativeResult = checked("openBeneath") {
        descriptors.add(WindowsBuffers.text(descriptor, descriptorLength))
        val directory = handles[parent] as? WindowsNode.Directory
        val isRefused = isRefusingDontReparse && request.objectAttributes and WindowsConstants.OBJ_DONT_REPARSE != 0
        val text = WindowsBuffers.text(name, nameLength)
        val refusal = INVALID_HANDLE.takeIf { directory == null }
            ?: WindowsConstants.ERROR_INVALID_PARAMETER.takeIf { isRefused }
        refusal?.let { code -> NativeResult.failure(code) } ?: opened(directory ?: root, text, request)
    }

    override fun close(handle: Long): NativeResult {
        if (handles.remove(handle) == null) return NativeResult.failure(INVALID_HANDLE)
        return NativeResult.success(0)
    }

    override fun read(handle: Long, position: Long, buffer: ByteBuffer, length: Int): NativeResult = checked("read") {
        val file = handles.getValue(handle) as WindowsNode.File
        val count = (file.content.size - position).coerceIn(minimumValue = 0, maximumValue = length.toLong()).toInt()
        repeat(count) { index -> buffer.put(index, file.content[position.toInt() + index]) }
        NativeResult.success(count.toLong())
    }

    override fun write(handle: Long, position: Long, buffer: ByteBuffer, length: Int): NativeResult = checked("write") {
        val file = handles.getValue(handle) as WindowsNode.File
        val end = position.toInt() + length
        val grown = file.content.copyOf(maxOf(a = end, b = file.content.size))
        repeat(length) { index -> grown[position.toInt() + index] = buffer.get(index) }
        file.content = grown
        NativeResult.success(length.toLong())
    }

    override fun flush(handle: Long): NativeResult = checked("flush") {
        flushes += 1
        NativeResult.success(0)
    }

    override fun stat(handle: Long, buffer: ByteBuffer): NativeResult = checked("stat") {
        val node = handles.getValue(handle)
        val tag = (node as? WindowsNode.Link)?.tag ?: 0
        WindowsBuffers.stat(
            target = buffer,
            attributes = attributesOf(node),
            tag = tag,
            size = sizeOf(node),
            modifiedMillis = node.id,
        )
        NativeResult.success(0)
    }

    override fun identify(handle: Long, buffer: ByteBuffer): NativeResult = checked("identify") {
        WindowsBuffers.identity(buffer, volume = VOLUME, id = handles.getValue(handle).id)
        NativeResult.success(0)
    }

    override fun readDirectory(handle: Long, buffer: ByteBuffer, length: Int, restart: Boolean): NativeResult =
        checked("readDirectory") {
            val directory = handles.getValue(handle) as WindowsNode.Directory
            val names = listOf(".", "..") + directory.children.keys
            val cursor = 0.takeIf { restart } ?: cursors.getValue(handle)
            val page = names.drop(cursor).take(pageSize)
            cursors[handle] = cursor + page.size
            WindowsBuffers.entries(buffer, page)
            NativeResult.failure(WindowsConstants.ERROR_NO_MORE_FILES).takeIf { page.isEmpty() }
                ?: NativeResult.success(length.toLong())
        }

    override fun rename(
        handle: Long,
        targetParent: Long,
        name: ByteBuffer,
        nameLength: Int,
        replaces: Boolean,
    ): NativeResult = checked("rename") {
        val node = handles.getValue(handle)
        val target = handles.getValue(targetParent) as WindowsNode.Directory
        val text = WindowsBuffers.text(name, nameLength)
        val isRefused = !replaces && text in target.children
        NativeResult.failure(ALREADY_EXISTS).takeIf { isRefused } ?: moved(node, target, text)
    }

    override fun dispose(handle: Long): NativeResult = checked("dispose") {
        val node = handles.getValue(handle)
        val isFull = node is WindowsNode.Directory && node.children.isNotEmpty()
        NativeResult.failure(NOT_EMPTY).takeIf { isFull } ?: removed(node)
    }

    override fun finalPath(handle: Long, buffer: ByteBuffer, length: Int): NativeResult = checked("finalPath") {
        val path = finalPathOverride ?: pathOf(handles.getValue(handle))
        WindowsBuffers.write(buffer, path.take(length))
        NativeResult.success(path.length.toLong())
    }

    override fun readReparse(handle: Long, buffer: ByteBuffer, length: Int): NativeResult = checked("readReparse") {
        val link = handles.getValue(handle) as? WindowsNode.Link
        link?.let { found -> reparseOf(found, buffer) } ?: NativeResult.failure(NOT_REPARSE)
    }

    override fun writeReparse(handle: Long, buffer: ByteBuffer, length: Int): NativeResult = checked("writeReparse") {
        val node = handles.getValue(handle)
        val link = WindowsNode.Link(node.id, ReparseRecords.decode(buffer, length).orEmpty(), WindowsBuffers.SYMLINK)
        node.parent?.let { parent -> attached(parent, node.name, link) }
        handles[handle] = link
        NativeResult.success(0)
    }

    override fun lock(handle: Long, isExclusive: Boolean): NativeResult = checked("lock") {
        val file = handles.getValue(handle) as WindowsNode.File
        val isHeld = file.isHeldElsewhere || file.isLocked
        NativeResult.failure(WindowsConstants.ERROR_LOCK_VIOLATION).takeIf { isHeld } ?: locked(file, isLocked = true)
    }

    override fun unlock(handle: Long): NativeResult = checked("unlock") {
        locked(handles.getValue(handle) as WindowsNode.File, isLocked = false)
    }

    override fun setAttributes(handle: Long, attributes: Int): NativeResult = checked("setAttributes") {
        handles.getValue(handle).isReadOnly = attributes and WindowsConstants.ATTRIBUTE_READONLY != 0
        NativeResult.success(0)
    }

    override fun currentUserSid(buffer: ByteBuffer, length: Int): NativeResult = checked("currentUserSid") {
        WindowsBuffers.write(buffer, sid.take(length))
        NativeResult.success(sid.length.toLong())
    }

    override fun ownerSid(handle: Long, buffer: ByteBuffer, length: Int): NativeResult = checked("ownerSid") {
        WindowsBuffers.write(buffer, sid.take(length))
        NativeResult.success(sid.length.toLong())
    }

    private fun opened(directory: WindowsNode.Directory, text: String, request: OpenRequest): NativeResult {
        if (text.isEmpty()) return handleOf(directory)
        return child(directory, text, request)
    }

    private fun child(directory: WindowsNode.Directory, name: String, request: OpenRequest): NativeResult {
        val existing = directory.children[name]
        val options = request.options
        val isDirectoryWanted = options and WindowsConstants.FILE_DIRECTORY_FILE != 0
        val isFileWanted = options and WindowsConstants.FILE_NON_DIRECTORY_FILE != 0
        val isLinkOpened = options and WindowsConstants.FILE_OPEN_REPARSE_POINT != 0
        val refusals = listOf(
            NOT_FOUND to (existing == null && request.disposition == WindowsConstants.FILE_OPEN),
            FILE_EXISTS to (existing != null && request.disposition == WindowsConstants.FILE_CREATE),
            DIRECTORY to (existing is WindowsNode.File && isDirectoryWanted),
            IS_DIRECTORY to (existing is WindowsNode.Directory && isFileWanted),
            CANT_ACCESS to (existing is WindowsNode.Link && !isLinkOpened),
        )
        val refusal = refusals.firstOrNull { (_, isRefused) -> isRefused }?.first
        return refusal?.let { code -> NativeResult.failure(code) }
            ?: handleOf(existing ?: created(directory, name, isDirectoryWanted))
    }

    private fun reparseOf(link: WindowsNode.Link, buffer: ByteBuffer): NativeResult {
        val written = WindowsBuffers.reparse(
            target = buffer,
            tag = link.tag,
            substitute = NT_PREFIX + link.target,
            print = link.target,
            isRelative = false,
        )
        return NativeResult.success(written.toLong())
    }

    private fun handleOf(node: WindowsNode): NativeResult {
        val handle = newId()
        handles[handle] = node
        cursors[handle] = 0
        return NativeResult.success(handle)
    }

    private fun checked(operation: String, action: () -> NativeResult): NativeResult {
        val code = failures.remove(operation) ?: return action()
        return NativeResult.failure(code)
    }
}
