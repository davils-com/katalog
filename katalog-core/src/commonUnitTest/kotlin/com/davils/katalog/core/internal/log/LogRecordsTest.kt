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

package com.davils.katalog.core.internal.log

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.fixture.BrokenLogger
import com.davils.katalog.core.fixture.LoggedRecord
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.RecordingLogger
import com.davils.katalog.core.fixture.ReenteringLogger
import com.davils.katalog.core.fixture.loggingTo
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.log.FailureLogging
import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.log.FileSystemLoggingBuilder
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

private const val MOUNTS: String = "katalog.mounts"
private const val WATCHERS: String = "katalog.watchers"
private const val ACCESS: String = "katalog.access"
private const val APPENDS: String = "katalog.appends"
private const val HEALTH: String = "katalog.health"
private const val SCHEME: String = "memory"
private const val UNAVAILABLE: String = "unavailable"
private const val ILLEGAL_STATE: String = "IllegalStateException"
private const val SECRET: String = "secret text of a failure"
private const val ATTEMPT: Long = 3L
private const val KEEP: Long = 5L
private const val NAMES: Long = 4L
private const val ACTUAL: Long = 9L
private const val ALLOWED: Long = 8L
private const val MOUNT_COUNT: Long = 2L
private const val BREACHES: Int = 8
private const val REJECTIONS: Long = 6L
private const val WARNINGS: Int = 3
private const val GAVE_UP_INDEX: Int = 3
private const val FOURTH: Long = 4L
private const val EIGHTH: Long = 8L
private const val LOSSES: Int = 5
private const val CLOSED_MESSAGE: String = "A file system was closed"
private const val EVENT_FAILED_MESSAGE: String =
    "The event bus failed to take an event; later failures of the event bus are not logged"

private val UNAVAILABLE_FAILURE: FileFailure = FileFailure.Unavailable(SECRET)

private fun recorded(
    configure: FileSystemLoggingBuilder.() -> Unit = {},
    block: FileSystemLog.() -> Unit,
): List<LoggedRecord> {
    val logger = RecordingLogger()
    val log = FileSystemLog(loggingTo(logger, configure))
    log.block()
    log.writer.failureCount shouldBe 0L
    return logger.records
}

private fun LoggedRecord.shouldBeAbout(level: LogLevel, logger: String) {
    this.level shouldBe level
    this.logger shouldBe logger
    text(SCHEME_KEY) shouldBe SCHEME
}

class LogRecordsTest : FunSpec({
    context("the mounts") {
        test("tell a created and a closed file system") {
            val records = recorded {
                mounts.created(count = MOUNT_COUNT.toInt())
                mounts.closed()
            }
            records.map { record -> record.level to record.logger } shouldBe listOf(
                LogLevel.Info to MOUNTS,
                LogLevel.Info to MOUNTS,
            )
            records.first().number(MOUNTS_KEY) shouldBe MOUNT_COUNT
            records.last().fields shouldBe emptyMap()
        }

        test("tell an attached, a refused and a detached mount") {
            val records = recorded {
                mounts.attached(scheme = MEMORY, isArchive = true, isWatched = false, isReadOnly = true)
                mounts.refused(MEMORY, UNAVAILABLE_FAILURE)
                mounts.detached(MEMORY)
            }
            val [attached, refused, detached] = records
            attached.shouldBeAbout(LogLevel.Info, MOUNTS)
            attached.flag(ARCHIVE_KEY) shouldBe true
            attached.flag(WATCHED_KEY) shouldBe false
            attached.flag(READ_ONLY_KEY) shouldBe true
            refused.shouldBeAbout(LogLevel.Warn, MOUNTS)
            refused.text(FAILURE_KEY) shouldBe UNAVAILABLE
            detached.shouldBeAbout(LogLevel.Info, MOUNTS)
        }

        test("show a failure of foreign code by its type unless failures are logged in full") {
            val cause = IllegalStateException(SECRET)
            val typed = recorded { mounts.providerCloseFailed(MEMORY, cause) }.single()
            typed.shouldBeAbout(LogLevel.Warn, MOUNTS)
            typed.text(FAILURE_TYPE_KEY) shouldBe ILLEGAL_STATE
            typed.cause.shouldBeNull()
            val full = recorded({ failures = FailureLogging.Full }) { mounts.providerCloseFailed(MEMORY, cause) }
            full.single().cause shouldBe cause
        }

        test("tell a failed archive once per file system and a failed lock once per mount") {
            val records = recorded {
                val first = writer.notesOrNull()
                val second = writer.notesOrNull()
                repeat(2) { mounts.archiveCloseFailed(IllegalStateException(SECRET)) }
                repeat(2) { mounts.lockReleaseFailed(MEMORY, first, IllegalStateException(SECRET)) }
                mounts.lockReleaseFailed(MEMORY, second, IllegalStateException(SECRET))
                mounts.lockReleaseFailed(MEMORY, null, IllegalStateException(SECRET))
            }
            records.map { record -> record.level } shouldBe List(WARNINGS) { LogLevel.Warn }
            records.first().text(FAILURE_TYPE_KEY) shouldBe ILLEGAL_STATE
            records.drop(1).forEach { record -> record.shouldBeAbout(LogLevel.Warn, MOUNTS) }
        }
    }

    context("the watchers") {
        test("tell every state with its scheme") {
            val records = recorded {
                watchers.watching(MEMORY)
                watchers.failed(scheme = MEMORY, attempt = ATTEMPT.toInt(), cause = UNAVAILABLE, delay = 2.seconds)
                watchers.recovered(MEMORY)
                watchers.gaveUp(MEMORY, cause = UNAVAILABLE)
                watchers.stopped(MEMORY)
                watchers.dropped(MEMORY)
            }
            records.map { record -> record.level } shouldBe listOf(
                LogLevel.Info,
                LogLevel.Warn,
                LogLevel.Info,
                LogLevel.Error,
                LogLevel.Info,
                LogLevel.Debug,
            )
            records.forEach { record -> record.shouldBeAbout(record.level, WATCHERS) }
            records[1].number(ATTEMPT_KEY) shouldBe ATTEMPT
            records[1].text(CAUSE_KEY) shouldBe UNAVAILABLE
            records[1].elapsed(DELAY_KEY) shouldBe 2.seconds
            records[GAVE_UP_INDEX].text(CAUSE_KEY) shouldBe UNAVAILABLE
        }

        test("tell a lost track of changes at its first, second and fourth occurrence, only while logging") {
            val notes = LogNotes()
            val records = recorded {
                repeat(LOSSES) { watchers.lostTrack(scheme = MEMORY, cause = TrackLoss.Backlog, notes = notes) }
                watchers.lostTrack(scheme = MEMORY, cause = TrackLoss.Provider, notes = null)
            }
            records.map { record -> record.number(OCCURRENCES_KEY) } shouldBe listOf(1L, 2L, FOURTH)
            records.forEach { record -> record.shouldBeAbout(LogLevel.Warn, WATCHERS) }
            records.first().text(CAUSE_KEY) shouldBe "Backlog"
        }
    }

    context("the access") {
        test("tells a denial without the principal unless principals are logged") {
            val unshown = recorded {
                access.denied(
                    scheme = MEMORY,
                    operation = FileOperation.Read,
                    refusal = AccessRefusal.ReservedName,
                    principal = "ada",
                )
            }
            val hidden = unshown.single()
            hidden.shouldBeAbout(LogLevel.Debug, ACCESS)
            hidden.text(OPERATION_KEY) shouldBe "Read"
            hidden.text(REFUSAL_KEY) shouldBe "reserved_name"
            hidden.text(PRINCIPAL_KEY).shouldBeNull()
            val shown = recorded({ arePrincipalsLogged = true }) {
                access.denied(
                    scheme = MEMORY,
                    operation = FileOperation.Read,
                    refusal = AccessRefusal.ReservedName,
                    principal = "ada",
                )
                access.denied(
                    scheme = MEMORY,
                    operation = FileOperation.Read,
                    refusal = AccessRefusal.ReservedName,
                    principal = null,
                )
            }
            shown.map { record -> record.text(PRINCIPAL_KEY) } shouldBe listOf("ada", null)
        }

        test("tells a broken limit and refused names") {
            val [exceeded, names] = recorded {
                access.exceeded(scheme = MEMORY, limit = FileLimit.FileSize, actual = ACTUAL, allowed = ALLOWED)
                access.namesRefused(MEMORY, NAMES.toInt())
            }
            exceeded.shouldBeAbout(LogLevel.Debug, ACCESS)
            exceeded.text(LIMIT_KEY) shouldBe "FileSize"
            exceeded.number(ACTUAL_KEY) shouldBe ACTUAL
            exceeded.number(ALLOWED_KEY) shouldBe ALLOWED
            names.shouldBeAbout(LogLevel.Debug, ACCESS)
            names.number(NAMES_KEY) shouldBe NAMES
        }

        test("tells breaches of a mount at powers of two with their count") {
            val records = recorded {
                val notes = writer.notesOrNull()
                repeat(BREACHES) { access.breached(MEMORY, FileOperation.Read, notes) }
                access.breached(MEMORY, FileOperation.Read, notes = null)
            }
            records.map { record -> record.number(OCCURRENCES_KEY) } shouldBe listOf(1L, 2L, FOURTH, EIGHTH)
            records.forEach { record -> record.shouldBeAbout(LogLevel.Warn, ACCESS) }
        }
    }

    context("the appenders") {
        test("tell a rotation and a failed rotation") {
            val [rotated, failed] = recorded {
                appends.rotated(MEMORY, keep = KEEP.toInt())
                appends.rotationFailed(MEMORY, UNAVAILABLE_FAILURE)
            }
            rotated.shouldBeAbout(LogLevel.Info, APPENDS)
            rotated.number(KEEP_KEY) shouldBe KEEP
            failed.shouldBeAbout(LogLevel.Warn, APPENDS)
            failed.text(FAILURE_KEY) shouldBe UNAVAILABLE
        }

        test("tell a failed close and a failed timed flush once per mount") {
            val records = recorded {
                val notes = writer.notesOrNull()
                repeat(2) {
                    appends.closeFailed(MEMORY, notes, UNAVAILABLE_FAILURE)
                    appends.flushFailed(MEMORY, notes, UNAVAILABLE_FAILURE)
                }
                appends.closeFailed(MEMORY, notes = null, failure = UNAVAILABLE_FAILURE)
            }
            records.size shouldBe 2
            records.forEach { record ->
                record.shouldBeAbout(LogLevel.Warn, APPENDS)
                record.text(FAILURE_KEY) shouldBe UNAVAILABLE
            }
        }
    }

    context("the health") {
        test("tells the edges of degradation and a failing event bus once") {
            val records = recorded {
                health.degraded()
                health.recovered()
                repeat(2) { health.eventFailed(IllegalStateException(SECRET)) }
            }
            records.map { record -> record.level to record.logger } shouldBe listOf(
                LogLevel.Warn to HEALTH,
                LogLevel.Info to HEALTH,
                LogLevel.Warn to HEALTH,
            )
            records.last().text(FAILURE_TYPE_KEY) shouldBe ILLEGAL_STATE
        }

        test("tells rejected events at powers of two") {
            val records = recorded {
                for (count in 1L..REJECTIONS) health.eventsRejected(count)
            }
            records.map { record -> record.number(REJECTED_KEY) } shouldBe listOf(1L, 2L, FOURTH)
            records.forEach { record -> record.level shouldBe LogLevel.Debug }
        }
    }

    context("a silenced mount") {
        test("is never logged about while the file system as a whole still is") {
            val records = recorded({ silence(MEMORY) }) {
                val notes = writer.notesOrNull()
                mounts.attached(scheme = MEMORY, isArchive = false, isWatched = false, isReadOnly = false)
                mounts.lockReleaseFailed(MEMORY, notes, IllegalStateException(SECRET))
                watchers.watching(MEMORY)
                access.breached(MEMORY, FileOperation.Read, notes)
                appends.closeFailed(MEMORY, notes, UNAVAILABLE_FAILURE)
                appends.rotated(MEMORY, keep = 1)
                health.degraded()
            }
            records.map { record -> record.logger } shouldBe listOf(HEALTH)
        }
    }

    context("a level below the threshold") {
        test("builds no record and claims no note") {
            val logger = RecordingLogger(threshold = LogLevel.Error)
            val log = FileSystemLog(loggingTo(logger))
            val notes = log.writer.notesOrNull()
            log.appends.closeFailed(MEMORY, notes, UNAVAILABLE_FAILURE)
            log.mounts.detached(MEMORY)
            logger.records.shouldBeEmpty()
            notes?.claim(APPENDER_CLOSE_NOTE) shouldBe true
        }
    }

    context("a writer") {
        test("writes nothing and claims nothing without a logger") {
            val log = FileSystemLog(FileSystemLogging.None)
            log.writer.notesOrNull().shouldBeNull()
            log.mounts.closed()
            log.mounts.detached(MEMORY)
            log.mounts.archiveCloseFailed(IllegalStateException(SECRET))
            log.health.eventFailed(IllegalStateException(SECRET))
            log.writer.isActive shouldBe false
            log.writer.failureCount shouldBe 0L
        }

        test("counts a logger that throws on a record written once") {
            val log = FileSystemLog(loggingTo(BrokenLogger { IllegalStateException(SECRET) }))
            log.mounts.archiveCloseFailed(IllegalStateException(SECRET))
            log.mounts.archiveCloseFailed(IllegalStateException(SECRET))
            log.writer.failureCount shouldBe 1L
        }

        test("skips a record written once from inside a logger on the same thread") {
            val logger = ReenteringLogger()
            val made = FileSystemLog(loggingTo(logger))
            logger.log = made
            logger.reenter = { inner -> inner.health.eventFailed(IllegalStateException(SECRET)) }
            made.mounts.closed()
            made.health.eventFailed(IllegalStateException(SECRET))
            logger.recorded shouldBe listOf(CLOSED_MESSAGE, EVENT_FAILED_MESSAGE)
        }

        test("tells powers of two from other counts") {
            isDue(0L) shouldBe false
            isDue(1L) shouldBe true
            isDue(ATTEMPT) shouldBe false
            isDue(FOURTH) shouldBe true
        }
    }
})
