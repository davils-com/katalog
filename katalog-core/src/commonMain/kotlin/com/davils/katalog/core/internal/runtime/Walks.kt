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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.FileEntry
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.Rollback
import com.davils.katalog.core.internal.snapshot.EntryFacts
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal class Walks(private val runtime: FileSystemRuntime, parallelism: Int) {
    private val listings: Semaphore = Semaphore(parallelism)

    fun walk(root: Path, glob: Glob, maxDepth: Int): Flow<FileResult<FileEntry>> = flow {
        val walk = Walk(
            root = root,
            glob = glob,
            report = Report(FileOperation.List, runtime.limitsOf(root)),
            isIgnored = runtime.ignoring(root),
        )
        var level = listOf(root)
        var depth = 0
        while (level.isNotEmpty() && depth < maxDepth && !walk.isStopped) {
            val listed = coroutineScope {
                level.map { path -> async { listings.withPermit { list(path) } } }.awaitAll()
            }
            level = listed.flatMap { result -> visited(walk, result) }
            depth++
        }
    }

    suspend fun list(path: Path): FileResult<List<EntryFacts>> {
        val entries = when (val listed = runtime.mutations.list(path, FileOperation.List)) {
            is FileResult.Success -> listed.value
            is FileResult.Failure -> return listed
        }
        return when (val facts = runtime.changes.listed(path, entries, runtime.ignoring(path))) {
            is ProviderResult.Success -> FileResult.Success(facts.value)
            is ProviderResult.Failure -> FileResult.Failure(path, facts.failure)
        }
    }

    private suspend fun FlowCollector<FileResult<FileEntry>>.visited(
        walk: Walk,
        result: FileResult<List<EntryFacts>>,
    ): List<Path> {
        val entries = when (result) {
            is FileResult.Success -> result.value
            is FileResult.Failure -> emptyList<EntryFacts>().also { emit(result) }
        }
        val next = mutableListOf<Path>()
        val candidates = entries.filterNot { facts -> walk.isIgnored(facts.path.segments) }
        val admitted = candidates.takeWhile { facts -> walk.admits(facts.path) }
        admitted.forEach { facts -> visit(walk, facts, next) }
        if (admitted.size < candidates.size && !walk.isStopped) stop(walk)
        return next
    }

    private suspend fun FlowCollector<FileResult<FileEntry>>.visit(
        walk: Walk,
        facts: EntryFacts,
        next: MutableList<Path>,
    ) {
        val relative = facts.path.relativeTo(walk.root) ?: RelativePath.trusted(facts.path.segments)
        if (walk.glob.matches(relative)) emit(FileResult.Success(FileEntry(runtime.snapshot, facts)))
        if (facts.attributes.isDirectory) next += facts.path
    }

    private suspend fun FlowCollector<FileResult<FileEntry>>.stop(walk: Walk) {
        walk.stopped()
        emit(FileResult.Failure(walk.root, walk.report.incomplete(Rollback.NotPossible)))
    }

    private class Walk(
        val root: Path,
        val glob: Glob,
        val report: Report,
        val isIgnored: (List<String>) -> Boolean,
    ) {
        var isStopped: Boolean = false

        fun admits(path: Path): Boolean = !isStopped && report.refusal(path) == null

        fun stopped() {
            isStopped = true
        }
    }
}
