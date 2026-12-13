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

import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.valueOrNull
import java.nio.file.CopyOption
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.DosFileAttributes
import java.nio.file.attribute.FileOwnerAttributeView
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFileAttributes

private const val POSIX_VIEW: String = "posix"

internal class JdkViews(private val directory: Path) {
    val isPosix: Boolean get() = POSIX_VIEW in directory.fileSystem.supportedFileAttributeViews()

    fun read(target: Path, isFollowingLinks: Boolean): BasicFileAttributes {
        val options = linkOptions(isFollowingLinks)
        if (isPosix) return Files.readAttributes(target, PosixFileAttributes::class.java, *options)
        return Files.readAttributes(target, DosFileAttributes::class.java, *options)
    }

    fun owned(target: Path, owner: String?, group: String?, isFollowingLinks: Boolean): Raw<Unit> = JdkFailures
        .attempted {
            val options = linkOptions(isFollowingLinks)
            val lookup = target.fileSystem.userPrincipalLookupService
            owner?.let { name ->
                val view = Files.getFileAttributeView(target, FileOwnerAttributeView::class.java, *options)
                view.owner = lookup.lookupPrincipalByName(name)
            }
            group?.let { name ->
                val view = Files.getFileAttributeView(target, PosixFileAttributeView::class.java, *options)
                view.setGroup(lookup.lookupPrincipalByGroupName(name))
            }
        }

    companion object {
        val NOFOLLOW: Array<LinkOption> = arrayOf(LinkOption.NOFOLLOW_LINKS)
        val REPLACING_MOVE: Array<CopyOption> = arrayOf(StandardCopyOption.ATOMIC_MOVE)
        private val FOLLOW: Array<LinkOption> = emptyArray()

        val isDefaultPosix: Boolean get() = POSIX_VIEW in FileSystems.getDefault().supportedFileAttributeViews()

        fun hasSecureStreams(candidates: List<Path>): Boolean =
            candidates.firstNotNullOfOrNull { candidate -> isSecureStream(candidate).valueOrNull() } == true

        fun isSecureStream(directory: Path): Raw<Boolean> = JdkFailures.attempted {
            Files.newDirectoryStream(directory).use { stream -> stream is SecureDirectoryStream<*> }
        }

        fun linkOptions(isFollowingLinks: Boolean): Array<LinkOption> = FOLLOW.takeIf { isFollowingLinks } ?: NOFOLLOW

        fun openOptions(request: OpenRequest): Set<OpenOption> {
            val isPlainWrite = request.isWriting && !request.isAppending
            val isCreatingMissing = request.isCreating && !request.isExclusive
            val candidates = listOf<Pair<OpenOption, Boolean>>(
                StandardOpenOption.READ to request.isReading,
                StandardOpenOption.WRITE to isPlainWrite,
                StandardOpenOption.APPEND to request.isAppending,
                StandardOpenOption.CREATE to isCreatingMissing,
                StandardOpenOption.CREATE_NEW to request.isExclusive,
                StandardOpenOption.TRUNCATE_EXISTING to request.isTruncating,
                StandardOpenOption.SYNC to request.isSyncing,
                StandardOpenOption.DSYNC to request.isDataSyncing,
                LinkOption.NOFOLLOW_LINKS to !request.isFollowingLinks,
            )
            return candidates.mapNotNullTo(LinkedHashSet()) { [option, isWanted] -> option.takeIf { isWanted } }
        }

        fun namesUpTo(entries: Iterator<Path>, count: Int): List<String> {
            val names = ArrayList<String>()
            while (names.size < count && entries.hasNext()) names.add(entries.next().fileName.toString())
            return names
        }
    }
}
