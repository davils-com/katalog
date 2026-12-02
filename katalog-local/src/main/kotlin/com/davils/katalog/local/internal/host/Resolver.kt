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

import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.SymbolicLinkPolicy

internal class Resolver(
    private val disk: DiskApi,
    private val root: DirectoryNode,
    private val rootPath: HostPath,
    private val policy: SymbolicLinkPolicy,
) {
    private val style = disk.style

    fun parentOf(names: List<String>): HostResult<Located> = locate(rootWalk(names), hops = 0, followsLeaf = false)

    fun leafOf(names: List<String>): HostResult<Located> =
        locate(rootWalk(names), hops = 0, followsLeaf = policy != SymbolicLinkPolicy.DoNotFollow)

    fun resolved(names: List<String>, followsLinks: Boolean): HostResult<Located> = when (followsLinks) {
        true -> leafOf(names)
        false -> parentOf(names)
    }

    private fun rootWalk(names: List<String>): Walk = Walk(
        anchor = root,
        isAnchorOwned = false,
        rootText = rootPath.rootText,
        anchorNames = rootPath.names,
        names = names,
    )

    private tailrec fun locate(walk: Walk, hops: Int, followsLeaf: Boolean): HostResult<Located> =
        when (val step = finalStep(walk, followsLeaf)) {
            is Step.Reached -> HostResult.Ok(step.located)

            is Step.Refused -> step.failure.failed()

            is Step.Redirect -> when (val next = rebased(walk, step, hops)) {
                is HostResult.Ok -> locate(next.value, hops + 1, followsLeaf)
                is HostResult.Failed -> next
            }
        }

    private fun finalStep(walk: Walk, followsLeaf: Boolean): Step {
        val step = descend(current = walk.anchor, isOwned = walk.isAnchorOwned, index = 0, walk = walk)
        if (!followsLeaf || step !is Step.Reached) return step
        return leafStep(step.located, walk)
    }

    private fun leafStep(located: Located, walk: Walk): Step {
        val attributes = disk.attributes(located.directory, located.name).valueOrNull()
        if (attributes?.kind != NodeKind.SymbolicLink) return Step.Reached(located)
        return located.use { link ->
            redirect(
                directory = link.directory,
                name = link.name,
                directoryNames = walk.names.dropLast(1),
                remaining = emptyList(),
            )
        }
    }

    private tailrec fun descend(current: DirectoryNode, isOwned: Boolean, index: Int, walk: Walk): Step {
        if (index == walk.names.lastIndex) return Step.Reached(Located(current, walk.names[index], isOwned))
        val entry = enter(current, index, walk)
        if (isOwned) current.close()
        return when (entry) {
            is Entry.Entered -> descend(current = entry.directory, isOwned = true, index = index + 1, walk = walk)
            is Entry.Stopped -> entry.step
        }
    }

    private fun enter(current: DirectoryNode, index: Int, walk: Walk): Entry {
        val name = walk.names[index]
        return when (val attributes = disk.attributes(current, name)) {
            is HostResult.Ok -> enterKind(current = current, kind = attributes.value.kind, index = index, walk = walk)
            is HostResult.Failed -> Entry.Stopped(Step.Refused(attributes.failure))
        }
    }

    private fun enterKind(current: DirectoryNode, kind: NodeKind, index: Int, walk: Walk): Entry {
        val name = walk.names[index]
        return when (kind) {
            NodeKind.Directory -> opened(disk.openDirectory(current, name))

            NodeKind.SymbolicLink -> Entry.Stopped(
                redirect(
                    directory = current,
                    name = name,
                    directoryNames = walk.names.take(index),
                    remaining = walk.names.drop(index + 1),
                ),
            )

            NodeKind.File, NodeKind.Other -> Entry.Stopped(Step.Refused(HostFailure.NotDirectory))
        }
    }

    private fun opened(result: HostResult<DirectoryNode>): Entry = when (result) {
        is HostResult.Ok -> Entry.Entered(result.value)
        is HostResult.Failed -> Entry.Stopped(Step.Refused(raced(result.failure)))
    }

    private fun raced(failure: HostFailure): HostFailure =
        HostFailure.NotFound.takeIf { failure == HostFailure.NotFound } ?: HostFailure.Confinement

    private fun redirect(
        directory: DirectoryNode,
        name: String,
        directoryNames: List<String>,
        remaining: List<String>,
    ): Step {
        if (policy == SymbolicLinkPolicy.DoNotFollow) return Step.Refused(HostFailure.Confinement)
        return when (val target = disk.readLink(directory, name)) {
            is HostResult.Ok -> Step.Redirect(
                directoryNames = directoryNames,
                target = target.value,
                remaining = remaining,
            )

            is HostResult.Failed -> Step.Refused(target.failure)
        }
    }

    private fun rebased(walk: Walk, redirect: Step.Redirect, hops: Int): HostResult<Walk> {
        val isWithinHops = hops < LocalLimits.MAX_LINK_HOPS
        val location = locationOf(walk, redirect).takeIf { isWithinHops }
        if (location == null) return (HostFailure.Confinement.takeIf { isWithinHops } ?: HostFailure.LinkLoop).failed()
        return anchored(location)
    }

    private fun locationOf(walk: Walk, redirect: Step.Redirect): Location? {
        val target = LinkTargets.parse(redirect.target, style, driveText = rootPath.rootText) ?: return null
        val targetRoot = target.rootText
        val base = walk.anchorNames + redirect.directoryNames
        val combined = LinkTargets.combine(base = base.takeIf { targetRoot == null }.orEmpty(), names = target.names)
        return Location(rootText = targetRoot ?: walk.rootText, names = combined + redirect.remaining)
    }

    private fun anchored(location: Location): HostResult<Walk> {
        val rootNames = rootPath.names
        val isSameRoot = NameRules.isSame(
            first = listOf(location.rootText),
            second = listOf(rootPath.rootText),
            style = style,
        )
        val isBelow = location.names.size > rootNames.size &&
            NameRules.isSame(first = location.names.take(rootNames.size), second = rootNames, style = style)
        if (isSameRoot && isBelow) return walkOf(rootWalk(location.names.drop(rootNames.size)))
        return outside(location)
    }

    private fun outside(location: Location): HostResult<Walk> {
        val anchorPath = HostPath.parseOrNull(location.rootText, style)
        if (policy != SymbolicLinkPolicy.Follow || anchorPath == null) return HostFailure.Confinement.failed()
        val walk = Walk(
            anchor = root,
            isAnchorOwned = false,
            rootText = location.rootText,
            anchorNames = emptyList(),
            names = location.names,
        )
        return walkOf(walk).then { usable -> anchoredAt(anchorPath, usable) }
    }

    private fun anchoredAt(anchorPath: HostPath, walk: Walk): HostResult<Walk> =
        disk.openRoot(anchorPath).map { anchor -> walk.copy(anchor = anchor, isAnchorOwned = true) }

    private fun walkOf(walk: Walk): HostResult<Walk> {
        val isUsable = walk.names.isNotEmpty() && NameRules.problemOf(walk.names, style) == null
        return HostResult.Ok(walk).takeIf { isUsable } ?: HostFailure.Confinement.failed()
    }

    private data class Walk(
        val anchor: DirectoryNode,
        val isAnchorOwned: Boolean,
        val rootText: String,
        val anchorNames: List<String>,
        val names: List<String>,
    )

    private data class Location(val rootText: String, val names: List<String>)

    private sealed interface Entry {
        class Entered(val directory: DirectoryNode) : Entry

        class Stopped(val step: Step) : Entry
    }

    private sealed interface Step {
        class Reached(val located: Located) : Step

        class Redirect(val directoryNames: List<String>, val target: String, val remaining: List<String>) : Step

        class Refused(val failure: HostFailure) : Step
    }
}
