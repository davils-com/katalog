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

package com.davils.katalog.core

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.access.AccessSubject
import com.davils.katalog.core.access.FileAccess
import com.davils.katalog.core.access.FileAccessBuilder
import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.file.Rollback
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.ignore.IgnoreRules
import com.davils.katalog.core.limit.ArchiveLimits
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.mount.MountBuilder
import com.davils.katalog.core.mount.MountSource
import com.davils.katalog.core.mount.RestartBackoff
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val STRANGER: String = "stranger"
private val PATH: Path = Path.parse("memory://a")
private val ATTRIBUTES: FileAttributes = FileAttributes(FileKind.File, 0L, Instant.fromEpochMilliseconds(0L))

private fun sourceOf(block: MountBuilder.() -> Unit): MountSource? {
    val builder = MountBuilder(MEMORY)
    builder.block()
    builder.validate()
    return builder.build().source
}

private const val OTHER_A_ZIP: String = "other://a.zip"

class ValueEqualityTest : FunSpec({
    context("every value") {
        test("differs from a value of another type") {
            val builder = FileAccessBuilder()
            builder.deny("a")
            val access = builder.build()
            val values: List<Any> = listOf(
                FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory),
                FileFailure.AccessDenied(FileOperation.Read, AccessRefusal.ReservedName),
                FileFailure.LimitExceeded(limit = FileLimit.Depth, actual = 1L, allowed = 0L),
                FileFailure.Unsupported(FileOperation.Read),
                FileFailure.Conflict(ModificationStamp(1L), null),
                FileFailure.Corrupt("x"),
                FileFailure.TimedOut(1.seconds),
                FileFailure.Unavailable("x"),
                FileFailure.Failed(IllegalStateException("failed")),
                FileFailure.Incomplete(
                    operation = FileOperation.Read,
                    completed = 0,
                    failures = emptyList(),
                    omitted = 0,
                    rollback = Rollback.Completed,
                ),
                FileResult.Success(1),
                FileResult.Failure(PATH, FileFailure.NotFound),
                ProviderResult.Success(1),
                ProviderResult.Failure(FileFailure.NotFound),
                ProviderHint.Touched(RelativePath.EMPTY),
                ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true),
                ProviderHint.Moved(RelativePath.EMPTY, RelativePath.EMPTY),
                DirectoryEntry("a", ATTRIBUTES),
                ATTRIBUTES,
                FileOwner("a"),
                access,
                access.rules.single(),
                AccessRefusal.DeniedByRule("a", AccessSubject.Anyone),
                AccessSubject.Role("a"),
                WatcherState.Restarting(1, "x"),
                WatcherState.Failed("x"),
                FileLimits.DEFAULT,
                ArchiveLimits.DEFAULT,
                RestartBackoff.DEFAULT,
                IgnoreRules.NONE,
                Glob.MATCH_ALL,
                PATH,
                RelativePath.EMPTY,
                checkNotNull(sourceOf { provider = memoryProvider() }),
                checkNotNull(sourceOf { archive(Path.parse(OTHER_A_ZIP)) }),
            )
            values.forEach { value ->
                (value == STRANGER) shouldBe false
                value shouldBe value
                (value.hashCode() == value.hashCode()) shouldBe true
            }
        }

        test("shows mount sources and watcher states without secrets") {
            checkNotNull(sourceOf { provider = memoryProvider() }).toString() shouldBe "Provider(MemoryProvider)"
            val archived = checkNotNull(sourceOf { archive(Path.parse(OTHER_A_ZIP)) })
            archived.toString() shouldBe "Archive(\"other://a.zip\")"
            val archive = sourceOf { archive(Path.parse(OTHER_A_ZIP)) }.shouldBeInstanceOf<MountSource.Archive>()
            archive.path shouldBe Path.parse(OTHER_A_ZIP)
            WatcherState.Restarting(1, "x").toString() shouldBe "Restarting(attempt=1, cause=x)"
            WatcherState.Restarting(1, "x").attempt shouldBe 1
            WatcherState.Failed("x").toString() shouldBe "Failed(cause=x)"
            val states = listOf(WatcherState.Starting, WatcherState.Watching, WatcherState.Stopped)
            states.map { state -> state.toString() } shouldBe
                listOf("Starting", "Watching", "Stopped")
            (FileAccess.ALLOW_ALL == FileAccessBuilder().build()) shouldBe true
            FileFailure.Failed(object : RuntimeException() {}).toString() shouldBe "Failed()"
            val anonymous = checkNotNull(sourceOf { provider = object : FileProvider by memoryProvider() {} })
            anonymous.toString() shouldBe "Provider()"
        }
    }
})
