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

package com.davils.katalog.local.internal.watch

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NameRules
import com.davils.katalog.local.internal.host.map
import com.davils.katalog.local.internal.host.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard
import kotlin.time.Duration

internal class JdkWatcher private constructor(
    private val api: WatchServiceApi,
    private val cap: Int,
    private val style: PathStyle,
) : Watcher {
    private val guard = guard()
    private val directories = LinkedHashMap<Long, List<String>>()
    private val tokens = LinkedHashMap<List<String>, Long>()
    private var isPartial = false

    override val coverage: WatchCoverage
        get() = guard.locked { WatchCoverage.Partial.takeIf { isPartial } ?: WatchCoverage.Full }

    val watched: Int get() = guard.locked { directories.size }

    override fun poll(timeout: Duration): HostResult<List<WatchHint>> =
        api.poll(timeout.inWholeMilliseconds).map { signal -> signal?.let(::hintsOf).orEmpty() }

    override fun close() {
        api.close()
    }

    private fun registeredTree(start: List<String>) {
        val pending = ArrayDeque(listOf(start))
        while (pending.isNotEmpty()) {
            val names = pending.removeFirst()
            val token = registered(names)
            val children = token?.let { subdirectoriesOf(names) }.orEmpty()
            pending.addAll(children)
        }
    }

    private fun registered(names: List<String>): Long? {
        val token = registeredUnlessFull(names)
        guard.locked {
            if (token == null) isPartial = true
            if (token != null) remember(token, names)
        }
        return token
    }

    private fun registeredUnlessFull(names: List<String>): Long? {
        val isFull = guard.locked { directories.size >= cap }
        if (isFull) return null
        return api.register(names).valueOrNull()
    }

    private fun remember(token: Long, names: List<String>) {
        directories[token] = names
        tokens[names] = token
    }

    private fun subdirectoriesOf(names: List<String>): List<List<String>> {
        val found = api.subdirectories(names, cap).valueOrNull()
        if (found == null) guard.locked { isPartial = true }
        val usable = found.orEmpty().filter { name -> NameRules.isValid(name, style) }
        return usable.map { name -> names + name }
    }

    private fun hintsOf(signal: WatchSignal): List<WatchHint> {
        val directory = guard.locked { directories[signal.token] } ?: return emptyList()
        val hints = signal.events.flatMap { event -> hintsOf(directory, event) }
        if (!signal.isValid) forget(directory)
        return hints
    }

    private fun hintsOf(directory: List<String>, event: RawWatchEvent): List<WatchHint> = when (event.kind) {
        RawWatchEvent.Kind.Overflow -> listOf(WatchHint(WatchKind.Overflow, directory))

        RawWatchEvent.Kind.Created, RawWatchEvent.Kind.Deleted, RawWatchEvent.Kind.Modified -> childHints(
            directory,
            event,
        )
    }

    private fun childHints(directory: List<String>, event: RawWatchEvent): List<WatchHint> {
        val name = event.name?.takeIf { candidate -> NameRules.isValid(candidate, style) } ?: return emptyList()
        val names = directory + name
        if (event.kind == RawWatchEvent.Kind.Deleted) forget(names)
        val hint = when (event.kind == RawWatchEvent.Kind.Created) {
            true -> created(names)
            false -> WatchHint(kinds.getValue(event.kind), names)
        }
        return listOf(hint)
    }

    private fun created(names: List<String>): WatchHint {
        val isDirectory = api.isDirectory(names)
        if (isDirectory) registeredTree(names)
        return WatchHint(WatchKind.Created, names, isDirectory)
    }

    private fun forget(names: List<String>) {
        val token = guard.locked {
            val removed = tokens.remove(names)
            removed?.let { directories.remove(it) }
            removed
        }
        token?.let(api::cancel)
    }

    companion object {
        private val kinds: Map<RawWatchEvent.Kind, WatchKind> = mapOf(
            RawWatchEvent.Kind.Deleted to WatchKind.Removed,
            RawWatchEvent.Kind.Modified to WatchKind.Modified,
        )

        fun start(api: WatchServiceApi, cap: Int, style: PathStyle): HostResult<JdkWatcher> {
            val watcher = JdkWatcher(api, cap, style)
            val root = api.register(emptyList())
            if (root !is HostResult.Ok) api.close()
            return root.map { token ->
                watcher.guard.locked { watcher.remember(token, emptyList()) }
                watcher.subdirectoriesOf(emptyList()).forEach(watcher::registeredTree)
                watcher
            }
        }
    }
}
