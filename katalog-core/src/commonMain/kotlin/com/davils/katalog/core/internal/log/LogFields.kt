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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.internal.telemetry.Outcome
import com.davils.katalog.core.path.Scheme
import com.davils.kore.kheck.record.LogEventBuilder

internal fun LogEventBuilder.scheme(scheme: Scheme) {
    field(name = SCHEME_KEY, value = scheme.value)
}

internal fun LogEventBuilder.fileFailure(failure: FileFailure, writer: LogWriter) {
    field(name = FAILURE_KEY, value = writer.bounded(Outcome.of(failure)))
}

internal fun isDue(count: Long): Boolean = count > 0L && count and count - 1L == 0L
