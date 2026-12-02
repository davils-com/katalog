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
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.testing.ProviderCheck

private const val GROUP: String = "attributes"
private const val KIND: String = "the kind"

internal class AttributeChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "reports not found for a path that is not there") {
            subject.use { provider ->
                Expect.failure(provider.attributes(Seed.MISSING), FileFailure.NotFound, "a missing path")
            }
        },
        ProviderCheck(group = GROUP, name = "reports a file with its size") {
            subject.use { provider ->
                val attributes = Expect.success(provider.attributes(Seed.A), "the attributes of a file")
                Expect.equal(actual = attributes.kind, expected = FileKind.File, what = KIND)
                Expect.equal(actual = attributes.size, expected = Seed.HELLO_BYTES.size.toLong(), what = "the size")
            }
        },
        ProviderCheck(group = GROUP, name = "reports a directory") {
            subject.use { provider ->
                val attributes = Expect.success(provider.attributes(Seed.ONE), "the attributes of a directory")
                Expect.equal(actual = attributes.kind, expected = FileKind.Directory, what = KIND)
            }
        },
        ProviderCheck(group = GROUP, name = "reports the root as a directory") {
            subject.use { provider ->
                val attributes = Expect.success(provider.attributes(RelativePath.EMPTY), "the attributes of the root")
                Expect.equal(actual = attributes.kind, expected = FileKind.Directory, what = KIND)
            }
        },
    )
}
