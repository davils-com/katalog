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

import com.davils.katalog.files.internal.disk.ReparsePoints
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.katalog.files.internal.windows.NtApi
import com.davils.katalog.files.internal.windows.NtConstants
import com.davils.katalog.files.internal.windows.NtErrors
import com.davils.katalog.files.internal.windows.NtRequest
import com.davils.katalog.files.internal.windows.NtTimes

private const val VOLUME: Long = 0x5EED
private const val AT_END: Long = -1
private const val EXTENDED: String = """\\?\"""
private const val NT_PREFIX: String = """\??\"""
private const val SELF: String = "."
private const val PARENT: String = ".."
private const val FORBIDDEN: String = """\/:"""
private const val WRITING: Int = NtConstants.FILE_WRITE_DATA or NtConstants.FILE_APPEND_DATA

internal class FakeNtApi : NtTree(), NtApi {
    var isRefusingDontReparse: Boolean = false
    var pageSize: Int = Int.MAX_VALUE
    var sid: String = "S-1-5-21-1-2-3-1001"
    var finalPathOverride: String? = null
    var reportedCount: Long? = null
    var hostileStat: ByteArray? = null
    var hostileIdentity: ByteArray? = null
    var hostilePage: ByteArray? = null
    var hostileReparse: ByteArray? = null
    var flushes: Int = 0
    val closes: MutableList<Long> = ArrayList()
    val truncations: MutableList<Long> = ArrayList()
    val basics: MutableList<Pair<NtTimes, Int>> = ArrayList()
    val writtenRecords: MutableList<ByteArray> = ArrayList()
    val rootPaths: MutableList<String> = ArrayList()

    override fun openRoot(path: String, isSearching: Boolean): Long = checked("openRoot") {
        rootPaths.add(path)
        val access = NtConstants.FILE_READ_DATA.takeUnless { isSearching } ?: 0
        located(path)?.let { found ->
            val isDenied = found.deniedAccess and access != 0
            refused(NtErrors.ERROR_ACCESS_DENIED to isDenied)
                ?: handleOf(node = found, parent = found.parent, name = found.name, access = access)
        } ?: -NtErrors.ERROR_PATH_NOT_FOUND.toLong()
    }

    override fun openBeneath(parent: Long, name: String, request: NtRequest, descriptor: String): Long =
        checked("openBeneath") {
            requests.add(request)
            openedNames.add(name)
            descriptors.add(descriptor)
            val opened = handles[parent]
            val directory = opened?.node as? NtNode.Directory
            val isFlagRefused = isRefusingDontReparse && request.objectAttributes and NtConstants.OBJ_DONT_REPARSE != 0
            val refusal = refused(
                NtErrors.ERROR_INVALID_HANDLE to (directory == null),
                NtErrors.ERROR_INVALID_PARAMETER to isFlagRefused,
                NtErrors.ERROR_INVALID_NAME to name.any { character -> character in FORBIDDEN },
            )
            val entered = directory?.let { found -> NtEntry(this, found, opened).entered(name, request, descriptor) }
            refusal ?: entered ?: -NtErrors.ERROR_INVALID_HANDLE.toLong()
        }

    override fun close(handle: Long): Long {
        closes.add(handle)
        val opened = handles.remove(handle) ?: return -NtErrors.ERROR_INVALID_HANDLE.toLong()
        val file = opened.node as? NtNode.File
        file?.run { locks.removeAll { lock -> lock.handle == handle } }
        return 0
    }

    override fun finalPath(handle: Long, target: ByteArray): Long = checked("finalPath") {
        withNode(handle, right = 0) { opened ->
            val extended = EXTENDED + pathOf(opened.node)
            written(target, finalPathOverride ?: extended)
        }
    }

    override fun currentUserSid(target: ByteArray): Long = checked("currentUserSid") { written(target, sid) }

    override fun read(handle: Long, position: Long, target: ByteArray, offset: Int, length: Int): Long =
        checked("read") {
            withFile(handle, NtConstants.FILE_READ_DATA) { _, file ->
                val count = (file.content.size - position).coerceIn(minimumValue = 0, maximumValue = length.toLong())
                val start = position.toInt()
                file.content.copyInto(
                    destination = target,
                    destinationOffset = offset,
                    startIndex = start,
                    endIndex = start + count.toInt(),
                )
                reportedCount ?: count
            }
        }

    override fun write(handle: Long, position: Long, source: ByteArray, offset: Int, length: Int): Long =
        checked("write") {
            withFile(handle, WRITING) { opened, file ->
                val isAppending = position == AT_END || !opened.allows(NtConstants.FILE_WRITE_DATA)
                val start = file.content.size.takeIf { isAppending } ?: position.toInt()
                val grown = file.content.copyOf(maxOf(a = start + length, b = file.content.size))
                source.copyInto(
                    destination = grown,
                    destinationOffset = start,
                    startIndex = offset,
                    endIndex = offset + length,
                )
                file.content = grown
                reportedCount ?: length.toLong()
            }
        }

    override fun flush(handle: Long): Long = checked("flush") {
        withNode(handle, right = 0) {
            flushes += 1
            0
        }
    }

    override fun truncate(handle: Long, size: Long): Long = checked("truncate") {
        withFile(handle, NtConstants.FILE_WRITE_DATA) { _, file ->
            file.content = file.content.copyOf(size.toInt())
            truncations.add(size)
            0
        }
    }

    override fun lock(handle: Long, position: Long, size: Long, isExclusive: Boolean): Long = checked("lock") {
        withFile(handle, right = 0) { _, file ->
            val isConflicting = file.isHeldElsewhere ||
                file.locks.any { lock ->
                    lock.overlaps(start = position, length = size) && (lock.isExclusive || isExclusive)
                }
            refused(
                NtErrors.ERROR_LOCK_VIOLATION to isConflicting,
            ) ?: added(
                file,
                NtNode.Lock(handle = handle, position = position, size = size, isExclusive = isExclusive),
            )
        }
    }

    override fun unlock(handle: Long, position: Long, size: Long): Long = checked("unlock") {
        withFile(handle, right = 0) { _, file ->
            val held = file.locks.firstOrNull { lock ->
                lock.handle == handle && lock.position == position && lock.size == size
            }
            val isRemoved = held != null && file.locks.remove(held)
            refused(NtErrors.ERROR_NOT_LOCKED to !isRemoved) ?: 0
        }
    }

    override fun stat(handle: Long, target: ByteArray): Long = checked("stat") {
        withNode(handle, right = 0) { opened ->
            NtBytes.stat(target, opened.node)
            overlaid(target, hostileStat)
            0
        }
    }

    override fun identify(handle: Long, target: ByteArray): Long = checked("identify") {
        withNode(handle, right = 0) { opened ->
            NtBytes.identity(target = target, volume = VOLUME, id = opened.node.id)
            overlaid(target, hostileIdentity)
            0
        }
    }

    override fun readDirectory(handle: Long, target: ByteArray, isRestarting: Boolean): Long =
        checked("readDirectory") {
            val hostile = overlaid(target, hostilePage)
            hostile?.let { target.size.toLong() } ?: withNode(handle, NtConstants.FILE_READ_DATA) { opened ->
                paged(opened, target, isRestarting)
            }
        }

    override fun rename(handle: Long, targetParent: Long, name: String, isReplacing: Boolean): Long =
        checked("rename") {
            withNode(handle, NtConstants.DELETE) { opened ->
                val target = handles[targetParent]?.node as? NtNode.Directory
                val existing = target?.run { children[name] }
                val refusal = refused(
                    NtErrors.ERROR_INVALID_HANDLE to (target == null),
                    NtErrors.ERROR_ALREADY_EXISTS to (existing != null && !isReplacing),
                )
                refusal ?: target?.let { found ->
                    moved(
                        opened,
                        found,
                        name,
                    )
                } ?: -NtErrors.ERROR_INVALID_HANDLE.toLong()
            }
        }

    override fun link(handle: Long, targetParent: Long, name: String): Long = checked("link") {
        withNode(handle, right = 0) { opened ->
            val target = handles[targetParent]?.node as? NtNode.Directory
            val refusal = refused(
                NtErrors.ERROR_INVALID_HANDLE to (target == null),
                NtErrors.ERROR_ACCESS_DENIED to (opened.node is NtNode.Directory),
                NtErrors.ERROR_ALREADY_EXISTS to (target?.run { name in children } == true),
            )
            refusal ?: target?.let { found ->
                hardLinked(node = opened.node, target = found, name = name)
            } ?: -NtErrors.ERROR_INVALID_HANDLE.toLong()
        }
    }

    override fun dispose(handle: Long): Long = checked("dispose") {
        withNode(handle, NtConstants.DELETE) { opened ->
            val node = opened.node
            val isFull = (node as? NtNode.Directory)?.run { children.isNotEmpty() } == true
            val isReadOnly = node.attributes and NtConstants.ATTRIBUTE_READONLY != 0
            val refusal = refused(
                NtErrors.ERROR_ACCESS_DENIED to (opened.parent == null || isReadOnly),
                NtErrors.ERROR_DIR_NOT_EMPTY to isFull,
            )
            refusal ?: removed(opened)
        }
    }

    override fun readReparse(handle: Long, target: ByteArray): Long = checked("readReparse") {
        val hostile = overlaid(target, hostileReparse)
        hostile?.run { size.toLong() } ?: withNode(handle, right = 0) { opened ->
            val link = opened.node as? NtNode.Link
            link?.let { found -> reparseOf(target, found) } ?: -NtErrors.ERROR_NOT_A_REPARSE_POINT.toLong()
        }
    }

    override fun writeReparse(handle: Long, source: ByteArray, length: Int): Long = checked("writeReparse") {
        withNode(handle, right = 0) { opened ->
            writtenRecords.add(source.copyOf(length))
            val decoded = ReparsePoints.target(source, length)
            val target = decoded.valueOrNull().orEmpty()
            val node = opened.node
            val link = NtNode.Link(
                id = node.id,
                target = target,
                tag = NtBytes.getInt(source, 0),
                isDirectory = node is NtNode.Directory,
            )
            opened.parent?.let { parent -> attached(parent, opened.name, link) }
            opened.node = link
            0
        }
    }

    override fun setBasic(handle: Long, times: NtTimes, attributes: Int): Long = checked("setBasic") {
        withNode(handle, NtConstants.FILE_WRITE_ATTRIBUTES) { opened ->
            val node = opened.node
            basics.add(times to attributes)
            node.creation = times.creation.takeUnless { ticks -> ticks == 0L } ?: node.creation
            node.lastAccess = times.lastAccess.takeUnless { ticks -> ticks == 0L } ?: node.lastAccess
            node.lastWrite = times.lastWrite.takeUnless { ticks -> ticks == 0L } ?: node.lastWrite
            val isCleared = attributes == NtConstants.ATTRIBUTE_NORMAL
            node.attributes = 0.takeIf { isCleared } ?: attributes.takeUnless { bits -> bits == 0 } ?: node.attributes
            0
        }
    }

    override fun ownerSid(handle: Long, target: ByteArray): Long = checked("ownerSid") {
        withNode(handle, right = NtConstants.READ_CONTROL) { written(target, sid) }
    }

    private fun overlaid(target: ByteArray, hostile: ByteArray?): ByteArray? {
        val length = minOf(a = target.size, b = hostile?.size ?: 0)
        hostile?.copyInto(target, endIndex = length)
        return hostile
    }

    private fun reparseOf(target: ByteArray, link: NtNode.Link): Long {
        val length = NtBytes.reparse(
            target = target,
            tag = link.tag,
            substitute = NT_PREFIX + link.target,
            print = link.target,
        )
        return length.toLong()
    }

    private fun paged(opened: NtNode.Opened, target: ByteArray, isRestarting: Boolean): Long {
        val directory = opened.node as? NtNode.Directory
        val children = directory?.run { children.keys }.orEmpty()
        val names = listOf(SELF, PARENT) + children
        val cursor = 0.takeIf { isRestarting } ?: opened.cursor
        val remaining = names.drop(cursor)
        var used = 0
        val fitting = remaining.takeWhile { name ->
            used += NtBytes.sizeOf(name)
            used <= target.size
        }
        val page = fitting.take(pageSize)
        opened.cursor = cursor + page.size
        NtBytes.entries(target, page)
        val refusal = refused(
            NtErrors.ERROR_DIRECTORY to (directory == null),
            NtErrors.ERROR_NO_MORE_FILES to page.isEmpty(),
        )
        return refusal ?: target.size.toLong()
    }
}
