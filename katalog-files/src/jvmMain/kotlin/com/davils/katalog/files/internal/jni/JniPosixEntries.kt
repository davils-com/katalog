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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.posix.PosixEntries
import com.davils.katalog.files.internal.posix.PosixStat
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlin.time.Instant

private const val UTF8_WIDTH: Int = 3
private const val LISTING_BUFFER: Int = 65_536
private const val OMITTED: Long = -1

@DavilsPlatformBinding
internal class JniPosixEntries(private val platform: PosixPlatform) : PosixEntries {
    private val accessModes: Map<AccessMode, Int> = mapOf(
        AccessMode.Read to ACCESS_READ,
        AccessMode.Write to ACCESS_WRITE,
        AccessMode.Execute to ACCESS_EXECUTE,
    )
    private val deniedAccess: Set<Int> = setOf(platform.errnos.denied, platform.errnos.readOnly)

    override fun openDirectory(path: String): Raw<Int> {
        val text = DirectText.utf8(path)
        return platform.handle { PosixEntriesNative.openDirectory(text.buffer, text.length) }
    }

    override fun openDirectoryAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<Int> =
        opened(directory = directory, name = name, flags = OpenFlags.directory(isFollowingLinks), mode = 0)

    override fun openFileAt(directory: Int, name: String, request: OpenRequest, mode: Int): Raw<Int> =
        opened(directory = directory, name = name, flags = OpenFlags.of(request), mode = mode)

    override fun statAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<PosixStat> {
        val text = DirectText.utf8(name)
        val record = DirectBytes.allocated(PosixStatRecord.SIZE)
        return platform.checked({
            PosixEntriesNative.statAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                isFollowingLinks = isFollowingLinks,
                record = record,
            )
        }) { PosixStatRecord.decode(record) }
    }

    override fun makeDirectoryAt(directory: Int, name: String, mode: Int): Raw<Unit> {
        val text = DirectText.utf8(name)
        return platform.unit {
            PosixEntriesNative.makeDirectoryAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                mode = mode,
            )
        }
    }

    override fun symbolicLinkAt(target: String, directory: Int, name: String): Raw<Unit> {
        val pointed = DirectText.utf8(target)
        val text = DirectText.utf8(name)
        return platform.unit {
            PosixEntriesNative.symbolicLinkAt(
                target = pointed.buffer,
                targetLength = pointed.length,
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
            )
        }
    }

    override fun linkAt(sourceDirectory: Int, sourceName: String, directory: Int, name: String): Raw<Unit> {
        val source = DirectText.utf8(sourceName)
        val text = DirectText.utf8(name)
        return platform.unit {
            PosixEntriesNative.linkAt(
                sourceDirectory = sourceDirectory.toLong(),
                sourceName = source.buffer,
                sourceLength = source.length,
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
            )
        }
    }

    override fun readLinkAt(directory: Int, name: String): Raw<String> {
        val text = DirectText.utf8(name)
        val size = FileLimits.MAX_PATH_LENGTH * UTF8_WIDTH
        val buffer = DirectBytes.allocated(size)
        val read = platform.retried {
            PosixEntriesNative.readLinkAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                buffer = buffer,
                capacity = size,
            )
        }
        val failure = linkFailure(platform.failed(read)).takeIf { read < 0 }
            ?: FileError.NameTooLong.failed().takeIf { read >= size }
        return failure ?: Raw.Ok(DirectBytes.bytesOf(buffer, read.toInt()).decodeToString())
    }

    override fun unlinkAt(directory: Int, name: String, isDirectory: Boolean): Raw<Unit> {
        val text = DirectText.utf8(name)
        return platform.unit {
            PosixEntriesNative.unlinkAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                isDirectory = isDirectory,
            )
        }
    }

    override fun renameAt(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean,
    ): Raw<Unit> {
        val renamed = renamed(
            directory = directory,
            name = name,
            targetDirectory = targetDirectory,
            targetName = targetName,
            isExclusive = !isReplacing,
        )
        val code = (renamed as? Raw.Failed)?.code
        val isUnsupported = code == platform.errnos.invalid || code == platform.errnos.noCall
        val isFallback = isUnsupported && !isReplacing && platform.isRenameFallback
        if (!isFallback) return renamed
        return checkedRename(
            directory = directory,
            name = name,
            targetDirectory = targetDirectory,
            targetName = targetName,
        )
    }

    private fun checkedRename(directory: Int, name: String, targetDirectory: Int, targetName: String): Raw<Unit> {
        val existing = statAt(targetDirectory, targetName, isFollowingLinks = false)
        if (existing is Raw.Ok) return FileError.AlreadyExists.failed()
        return renamed(
            directory = directory,
            name = name,
            targetDirectory = targetDirectory,
            targetName = targetName,
            isExclusive = false,
        )
    }

    override fun names(directory: Int, limit: Int): Raw<List<String>> = platform
        .checked(
            { PosixEntriesNative.openListing(directory.toLong()) },
        ) { listing -> listing }
        .then { listing ->
            try {
                listed(listing, limit)
            } finally {
                PosixEntriesNative.closeListing(listing)
            }
        }

    override fun accessAt(directory: Int, name: String, mode: AccessMode): Raw<Boolean> {
        val text = DirectText.utf8(name)
        val bits = accessModes[mode] ?: 0
        val result = platform.retried {
            PosixEntriesNative.accessAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                mode = bits,
            )
        }
        val isGranted = result == 0L
        val isDenied = !isGranted && platform.codeOf(result) in deniedAccess
        return Raw.Ok(isGranted).takeIf { isGranted || isDenied } ?: platform.failed(result)
    }

    override fun changeModeAt(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> {
        val text = DirectText.utf8(name)
        return platform.unit {
            PosixEntriesNative.changeModeAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                mode = mode,
                isFollowingLinks = isFollowingLinks,
            )
        }
    }

    override fun changeOwnerAt(
        directory: Int,
        name: String,
        user: Int,
        group: Int,
        isFollowingLinks: Boolean,
    ): Raw<Unit> {
        val text = DirectText.utf8(name)
        return platform.unit {
            PosixEntriesNative.changeOwnerAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                user = user,
                group = group,
                isFollowingLinks = isFollowingLinks,
            )
        }
    }

    override fun setTimesAt(directory: Int, name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> {
        val text = DirectText.utf8(name)
        return platform.unit {
            PosixEntriesNative.setTimesAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                accessSeconds = secondsOf(change.lastAccess),
                accessNanos = nanosOf(change.lastAccess),
                modifiedSeconds = secondsOf(change.lastModified),
                modifiedNanos = nanosOf(change.lastModified),
                isFollowingLinks = isFollowingLinks,
            )
        }
    }

    private fun listed(listing: Long, limit: Int): Raw<List<String>> {
        val buffer = DirectBytes.allocated(LISTING_BUFFER)
        val names = ArrayList<String>()
        var read = platform.retried { PosixEntriesNative.readListing(listing, buffer, LISTING_BUFFER) }
        while (read > 0 && names.size <= limit) {
            names.addAll(ListingRecords.names(buffer, read.toInt()))
            read = platform.retried { PosixEntriesNative.readListing(listing, buffer, LISTING_BUFFER) }
        }
        val failure = platform.failed(read).takeIf { read < 0 }
        return failure ?: Raw.Ok(names).takeIf { names.size <= limit } ?: FileError.LimitExceeded.failed()
    }

    private fun opened(directory: Int, name: String, flags: Int, mode: Int): Raw<Int> {
        val text = DirectText.utf8(name)
        return platform.handle {
            PosixEntriesNative.openAt(
                directory = directory.toLong(),
                name = text.buffer,
                nameLength = text.length,
                flags = flags,
                mode = mode,
            )
        }
    }

    private fun renamed(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isExclusive: Boolean,
    ): Raw<Unit> {
        val source = DirectText.utf8(name)
        val target = DirectText.utf8(targetName)
        return platform.unit {
            PosixEntriesNative.renameAt(
                directory = directory.toLong(),
                name = source.buffer,
                nameLength = source.length,
                targetDirectory = targetDirectory.toLong(),
                targetName = target.buffer,
                targetLength = target.length,
                isExclusive = isExclusive,
            )
        }
    }

    private fun linkFailure(failure: Raw.Failed): Raw.Failed {
        val isNoLink = failure.code == platform.errnos.invalid
        return FileError.NotLink.failed(failure.code).takeIf { isNoLink } ?: failure
    }

    private fun secondsOf(time: Instant?): Long = time?.epochSeconds ?: 0

    private fun nanosOf(time: Instant?): Long {
        val nanos = time?.nanosecondsOfSecond
        return nanos?.toLong() ?: OMITTED
    }

    private companion object {
        const val ACCESS_READ: Int = 0x1
        const val ACCESS_WRITE: Int = 0x2
        const val ACCESS_EXECUTE: Int = 0x4
    }
}
