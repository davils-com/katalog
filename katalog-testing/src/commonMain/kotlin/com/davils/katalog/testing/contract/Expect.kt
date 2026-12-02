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

package com.davils.katalog.testing.contract

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.testing.ContractViolation

private const val NOTHING: String = "nothing"

internal object Expect {
    fun <T> equal(actual: T, expected: T, what: String) {
        if (actual != expected) throw ContractViolation("$what should be ${shown(expected)}, but was ${shown(actual)}")
    }

    fun isTrue(condition: Boolean, what: String) {
        if (!condition) throw ContractViolation(what)
    }

    fun <T> success(result: ProviderResult<T>, what: String): T = when (result) {
        is ProviderResult.Success -> result.value
        is ProviderResult.Failure -> throw ContractViolation("$what should succeed, not ${result.failure}")
    }

    fun failure(result: ProviderResult<*>, expected: FileFailure, what: String) {
        val actual = (result as? ProviderResult.Failure)?.failure
        if (actual != expected) throw ContractViolation("$what should fail with $expected, but was $result")
    }

    fun failureOf(result: ProviderResult<*>, what: String): FileFailure = when (result) {
        is ProviderResult.Success -> throw ContractViolation("$what should fail, but succeeded")
        is ProviderResult.Failure -> result.failure
    }

    private fun shown(value: Any?): String = value?.toString() ?: NOTHING
}
