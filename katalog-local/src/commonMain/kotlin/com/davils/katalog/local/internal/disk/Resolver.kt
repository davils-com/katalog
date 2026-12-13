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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.directories.HostPath
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileException
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.SymbolicLinkPolicy

internal class Resolver(
    val root: DiskDirectory,
    private val rootPath: HostPath,
    private val policy: SymbolicLinkPolicy,
    private val operation: FileOperation,
) {
    private val style = rootPath.style

    fun rootLocation(): Location = Location(root, emptyList())

    suspend fun parentOf(names: List<String>): Location = resolved(named(names), isFollowingLeaf = false)

    suspend fun leafOf(names: List<String>): Location =
        resolved(named(names), isFollowingLeaf = policy != SymbolicLinkPolicy.DoNotFollow)

    suspend fun anyOf(names: List<String>, isFollowingLeaf: Boolean): Location {
        if (names.isEmpty()) return rootLocation()
        return resolved(named(names), isFollowingLeaf = isFollowingLeaf && policy != SymbolicLinkPolicy.DoNotFollow)
    }

    private fun named(names: List<String>): List<String> {
        val refusal = FileFailure.ConfinementBreach.takeIf { names.isEmpty() }
            ?: FileFailure.Unsupported(operation).takeIf { !NameRules.isUsable(names, style) }
        if (refusal != null) throw Refused(refusal)
        return names
    }

    private suspend fun resolved(names: List<String>, isFollowingLeaf: Boolean): Location {
        val direct = Location(root, names)
        val isDirect = policy == SymbolicLinkPolicy.DoNotFollow || isPlain(names, isFollowingLeaf)
        if (isDirect) return direct
        return walked(names, hops = 0, isFollowingLeaf = isFollowingLeaf)
    }

    private suspend fun isPlain(names: List<String>, isFollowingLeaf: Boolean): Boolean {
        val probed = names.takeIf { isFollowingLeaf } ?: names.dropLast(1)
        val isLink = try {
            probed.isNotEmpty() && Location(root, probed).infoOrNull()?.isLink == true
        } catch (failure: FileException) {
            failure.error != FileError.NotDirectory
        }
        return !isLink
    }

    private suspend fun walked(names: List<String>, hops: Int, isFollowingLeaf: Boolean): Location {
        val beforeLeaf = names.lastIndex - 1
        val last = names.lastIndex.takeIf { isFollowingLeaf } ?: beforeLeaf
        val link = firstLink(names = names, index = 0, last = last) ?: return Location(root, names)
        val target = rebased(names = names, index = link, hops = hops)
        return target.outside ?: walked(target.names, hops = hops + 1, isFollowingLeaf = isFollowingLeaf)
    }

    private tailrec suspend fun firstLink(names: List<String>, index: Int, last: Int): Int? {
        val prefix = names.take(index + 1).takeIf { index <= last }
        val info = prefix?.let { found -> Location(root, found).infoOrNull() }
        if (info?.isDirectory != true) return index.takeIf { info?.isLink == true }
        return firstLink(names = names, index = index + 1, last = last)
    }

    private suspend fun rebased(names: List<String>, index: Int, hops: Int): Target {
        if (hops >= LocalLimits.MAX_LINK_HOPS) throw Refused(ProviderFailures.loop)
        val stored = Location(root, names.take(index + 1)).target()
        val [targetRoot, targetNames] = LinkTargets.parse(stored.toString(), style, driveText = rootPath.rootText)
            ?: throw Refused(FileFailure.ConfinementBreach)
        val base = (rootPath.names + names.take(index)).takeIf { targetRoot == null }.orEmpty()
        val combined = LinkTargets.combine(base = base, names = targetNames) + names.drop(index + 1)
        return anchored(rootText = targetRoot ?: rootPath.rootText, names = combined)
    }

    private fun anchored(rootText: String, names: List<String>): Target {
        val rootNames = rootPath.names
        val isSameRoot = NameRules.isSame(first = listOf(rootText), second = listOf(rootPath.rootText), style = style)
        val isBelow = names.size > rootNames.size &&
            NameRules.isSame(first = names.take(rootNames.size), second = rootNames, style = style)
        val inside = names.drop(rootNames.size).takeIf { isSameRoot && isBelow }
        return inside?.let { found -> Target(names = usable(found), outside = null) } ?: outside(rootText, names)
    }

    private fun outside(rootText: String, names: List<String>): Target {
        val anchor = HostPath.parseOrNull(rootText, style)
        if (policy != SymbolicLinkPolicy.Follow || anchor == null) throw Refused(FileFailure.ConfinementBreach)
        val base = root.disk.directory(anchor.toFilePath())
        return Target(names = usable(names), outside = Location(base, names))
    }

    private fun usable(names: List<String>): List<String> {
        val isUsable = names.isNotEmpty() && NameRules.isUsable(names, style)
        if (!isUsable) throw Refused(FileFailure.ConfinementBreach)
        return names
    }

    private class Target(val names: List<String>, val outside: Location?)
}
