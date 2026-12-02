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

package com.davils.katalog.core.file

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlin.time.Duration

private const val NONE: String = "none"

/**
 * Why an operation of a file system or of a provider did not succeed: the expected outcomes are typed values, never
 * exceptions.
 *
 * Providers report the failures of their own domain, such as [NotFound], [WrongKind] or [ConfinementBreach]; the file
 * system adds the ones it decides itself, such as [AccessDenied], [NotMounted], [TimedOut] or [Overloaded]. Every
 * `toString` shows names, numbers and simple type names only, and the texts a provider supplies escaped by
 * `SafeText`.
 *
 * @since 1.0.0
 */
public sealed interface FileFailure {
    /**
     * Nothing is at the path.
     *
     * @since 1.0.0
     */
    public object NotFound : FileFailure {
        /**
         * Returns `NotFound`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "NotFound"
    }

    /**
     * Something is already at the path.
     *
     * @since 1.0.0
     */
    public object AlreadyExists : FileFailure {
        /**
         * Returns `AlreadyExists`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "AlreadyExists"
    }

    /**
     * A directory that must be empty is not.
     *
     * @since 1.0.0
     */
    public object NotEmpty : FileFailure {
        /**
         * Returns `NotEmpty`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "NotEmpty"
    }

    /**
     * The target of a copy or a move lies inside its source, or is the root.
     *
     * @since 1.0.0
     */
    public object TargetInsideSource : FileFailure {
        /**
         * Returns `TargetInsideSource`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "TargetInsideSource"
    }

    /**
     * No mount holds the scheme of the path.
     *
     * @since 1.0.0
     */
    public object NotMounted : FileFailure {
        /**
         * Returns `NotMounted`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "NotMounted"
    }

    /**
     * Another lock holds the entry.
     *
     * @since 1.0.0
     */
    public object Locked : FileFailure {
        /**
         * Returns `Locked`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Locked"
    }

    /**
     * The mount already runs as many calls as it allows, and no place came free in time.
     *
     * @since 1.0.0
     */
    public object Overloaded : FileFailure {
        /**
         * Returns `Overloaded`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Overloaded"
    }

    /**
     * The provider found that the path would leave its root, such as through a symbolic link, and refused it.
     *
     * @since 1.0.0
     */
    public object ConfinementBreach : FileFailure {
        /**
         * Returns `ConfinementBreach`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "ConfinementBreach"
    }

    /**
     * The entry is of another kind than the operation needs.
     *
     * @property expected the kind the operation needs.
     * @property actual the kind the entry is.
     * @since 1.0.0
     */
    public class WrongKind(public val expected: FileKind, public val actual: FileKind) : FileFailure {
        private val facts: List<Any> get() = listOf(expected, actual)

        override fun equals(other: Any?): Boolean = other is WrongKind && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with both kinds.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "WrongKind(expected=$expected, actual=$actual)"
    }

    /**
     * The file system refused the operation before it reached the provider.
     *
     * @property operation the refused operation.
     * @property refusal why it was refused.
     * @since 1.0.0
     */
    public class AccessDenied(public val operation: FileOperation, public val refusal: AccessRefusal) : FileFailure {
        private val facts: List<Any> get() = listOf(operation, refusal)

        override fun equals(other: Any?): Boolean = other is AccessDenied && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the operation and the refusal.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "AccessDenied($operation, $refusal)"
    }

    /**
     * The operation ran into a limit.
     *
     * @property limit which limit.
     * @property actual the value that broke it, as far as it was counted.
     * @property allowed the value the limit allows.
     * @since 1.0.0
     */
    public class LimitExceeded(
        public val limit: FileLimit,
        public val actual: Long,
        public val allowed: Long,
    ) : FileFailure {
        private val facts: List<Any> get() = listOf(limit, actual, allowed)

        override fun equals(other: Any?): Boolean = other is LimitExceeded && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the limit and both values.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "LimitExceeded($limit, actual=$actual, allowed=$allowed)"
    }

    /**
     * The provider of the mount cannot do the operation, such as a write on a provider without that capability.
     *
     * @property operation the operation.
     * @since 1.0.0
     */
    public class Unsupported(public val operation: FileOperation) : FileFailure {
        private val facts: List<Any> get() = listOf(operation)

        override fun equals(other: Any?): Boolean = other is Unsupported && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the operation.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Unsupported($operation)"
    }

    /**
     * A conditional write found that the entry changed since the stamp it was handed.
     *
     * @property expected the stamp the write was handed.
     * @property actual the stamp the entry has now, or `null` if the snapshot does not know the entry.
     * @since 1.0.0
     */
    public class Conflict(public val expected: ModificationStamp, public val actual: ModificationStamp?) : FileFailure {
        private val facts: List<Any?> get() = listOf(expected, actual)

        override fun equals(other: Any?): Boolean = other is Conflict && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with both stamps.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Conflict(expected=$expected, actual=${actual ?: NONE})"
    }

    /**
     * The provider found the content broken, such as an archive whose checksum does not match.
     *
     * @property reason what the provider found, a short constant text of the provider.
     * @since 1.0.0
     */
    public class Corrupt(public val reason: String) : FileFailure {
        private val facts: List<Any> get() = listOf(reason)

        override fun equals(other: Any?): Boolean = other is Corrupt && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the reason escaped and shortened by `SafeText`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Corrupt(${SafeText.quoted(reason)})"
    }

    /**
     * A call to the provider took longer than the timeout of its mount and was cancelled.
     *
     * @property timeout the timeout that passed.
     * @since 1.0.0
     */
    public class TimedOut(public val timeout: Duration) : FileFailure {
        private val facts: List<Any> get() = listOf(timeout)

        override fun equals(other: Any?): Boolean = other is TimedOut && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the timeout.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "TimedOut($timeout)"
    }

    /**
     * The file system or the provider cannot serve the operation now, such as after it was closed.
     *
     * @property reason why, a short constant text.
     * @since 1.0.0
     */
    public class Unavailable(public val reason: String) : FileFailure {
        private val facts: List<Any> get() = listOf(reason)

        override fun equals(other: Any?): Boolean = other is Unavailable && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the reason escaped and shortened by `SafeText`.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Unavailable(${SafeText.quoted(reason)})"
    }

    /**
     * The provider threw [cause], which the file system contained.
     *
     * @property cause what the provider threw; never a cancellation of the caller and never fatal.
     * @since 1.0.0
     */
    public class Failed(public val cause: Throwable) : FileFailure {
        private val facts: List<Any> get() = listOf(cause)

        override fun equals(other: Any?): Boolean = other is Failed && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the simple type name of the cause and never its message.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Failed(${cause::class.simpleName.orEmpty()})"
    }

    /**
     * A recursive operation, or a move across mounts, did not complete: it did part of its work and lists every
     * failure it met.
     *
     * @property operation the operation.
     * @property completed how many entries it handled.
     * @param failures the failures it met, of which the first [FileSystemLimits.MAX_REPORTED_FAILURES] are kept.
     * @property omitted how many failures beyond [FileSystemLimits.MAX_REPORTED_FAILURES] were only counted.
     * @property rollback what became of the changes it had made.
     * @since 1.0.0
     */
    public class Incomplete(
        public val operation: FileOperation,
        public val completed: Int,
        failures: List<FileResult.Failure>,
        public val omitted: Int,
        public val rollback: Rollback,
    ) : FileFailure {
        /**
         * The failures, at most [FileSystemLimits.MAX_REPORTED_FAILURES], in the order they happened.
         *
         * @since 1.0.0
         */
        public val failures: List<FileResult.Failure> = keptOf(failures)

        private val facts: List<Any> get() = listOf(operation, completed, failures, omitted, rollback)

        private fun keptOf(failures: List<FileResult.Failure>): List<FileResult.Failure> {
            val kept = failures.take(FileSystemLimits.MAX_REPORTED_FAILURES)
            return kept.immutableList()
        }

        override fun equals(other: Any?): Boolean = other is Incomplete && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with its counts and the rollback, without the paths.
         *
         * @return the failure.
         * @since 1.0.0
         */
        override fun toString(): String = "Incomplete($operation, completed=$completed, " +
            "failures=${failures.size + omitted}, rollback=$rollback)"
    }
}
