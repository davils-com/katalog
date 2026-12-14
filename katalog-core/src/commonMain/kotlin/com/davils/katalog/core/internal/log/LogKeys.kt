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

internal const val FAILURE_TYPE_KEY: String = "error.type"
internal const val PRINCIPAL_KEY: String = "enduser.id"

internal const val SCHEME_KEY: String = "katalog.scheme"
internal const val OPERATION_KEY: String = "katalog.operation"
internal const val FAILURE_KEY: String = "katalog.failure"
internal const val OCCURRENCES_KEY: String = "katalog.occurrences"

internal const val MOUNTS_KEY: String = "katalog.mounts"
internal const val ARCHIVE_KEY: String = "katalog.mount.archive"
internal const val WATCHED_KEY: String = "katalog.mount.watched"
internal const val READ_ONLY_KEY: String = "katalog.mount.read_only"

internal const val ATTEMPT_KEY: String = "katalog.watcher.attempt"
internal const val CAUSE_KEY: String = "katalog.watcher.cause"
internal const val DELAY_KEY: String = "katalog.watcher.delay"

internal const val REFUSAL_KEY: String = "katalog.access.refusal"
internal const val LIMIT_KEY: String = "katalog.limit"
internal const val ACTUAL_KEY: String = "katalog.limit.actual"
internal const val ALLOWED_KEY: String = "katalog.limit.allowed"
internal const val NAMES_KEY: String = "katalog.names"
internal const val SKIPPED_KEY: String = "katalog.archive.skipped"

internal const val KEEP_KEY: String = "katalog.rotation.keep"

internal const val REJECTED_KEY: String = "katalog.events.rejected"
