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
import com.davils.katalog.core.path.Scheme
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val ROTATED: String = "An appender rotated its file"
private const val ROTATION_FAILED: String = "An appender could not rotate its file"
private const val CLOSE_FAILED: String =
    "An appender could not close its file; later failures of appenders on this mount are not logged"
private const val FLUSH_FAILED: String =
    "A timed flush of an appender failed; later failures of timed flushes on this mount are not logged"

internal class AppendLog(private val writer: LogWriter) {
    private val appends: Logger = writer.child("appends")

    fun rotated(scheme: Scheme, keep: Int) {
        writer.writeAbout(scheme, appends, LogLevel.Info) {
            scheme(scheme)
            field(name = KEEP_KEY, value = keep)
            ROTATED
        }
    }

    fun rotationFailed(scheme: Scheme, failure: FileFailure) {
        writer.writeAbout(scheme, appends, LogLevel.Warn) {
            scheme(scheme)
            fileFailure(failure, writer)
            ROTATION_FAILED
        }
    }

    fun closeFailed(scheme: Scheme, notes: LogNotes?, failure: FileFailure) {
        once(scheme = scheme, notes = notes, note = APPENDER_CLOSE_NOTE, failure = failure, message = CLOSE_FAILED)
    }

    fun flushFailed(scheme: Scheme, notes: LogNotes?, failure: FileFailure) {
        once(scheme = scheme, notes = notes, note = APPENDER_FLUSH_NOTE, failure = failure, message = FLUSH_FAILED)
    }

    private fun once(scheme: Scheme, notes: LogNotes?, note: Int, failure: FileFailure, message: String) {
        if (notes == null || writer.isSilenced(scheme)) return
        writer.writeOnce(notes = notes, note = note, logger = appends, level = LogLevel.Warn) {
            scheme(scheme)
            fileFailure(failure, writer)
            message
        }
    }
}
