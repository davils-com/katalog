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

package com.davils.katalog.testing.files

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileException
import com.davils.katalog.testing.ContractViolation

internal object FilesExpect {
    suspend fun failure(expected: FileError, what: String, block: suspend () -> Unit): FileException {
        val failure = try {
            block()
            null
        } catch (thrown: FileException) {
            thrown
        }
        val actual = failure ?: throw ContractViolation("$what should fail with $expected, but succeeded")
        if (actual.error != expected) {
            throw ContractViolation(
                "$what should fail with $expected, but was ${actual.error}",
            )
        }
        return actual
    }

    suspend fun onlyIf(condition: Boolean, block: suspend () -> Unit) {
        if (condition) block()
    }

    suspend fun refused(what: String, block: suspend () -> Unit) {
        val isRefused = try {
            block()
            false
        } catch (thrown: IllegalArgumentException) {
            !thrown.message.isNullOrBlank()
        }
        if (!isRefused) throw ContractViolation("$what should be refused")
    }
}
