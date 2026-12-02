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

private const val GROUP: String = "listing"
private const val LISTING: String = "the listing"

internal class ListingChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "lists the direct children and nothing deeper") {
            subject.use { provider ->
                val entries = Expect.success(provider.list(Seed.ONE), LISTING)
                val names = entries.map { entry -> entry.name }
                Expect.equal(actual = names.sorted(), expected = listOf("a.md", "two"), what = "the names")
            }
        },
        ProviderCheck(group = GROUP, name = "lists the root and hides staged writes") {
            subject.use { provider ->
                val entries = Expect.success(provider.list(RelativePath.EMPTY), LISTING)
                val names = entries.map { entry -> entry.name }.sorted()
                Expect.equal(actual = names, expected = listOf("a.md", "empty", "one"), what = "the names of the root")
            }
        },
        ProviderCheck(group = GROUP, name = "reports an empty directory as empty, not missing") {
            subject.use { provider ->
                Expect.equal(
                    actual = Expect.success(provider.list(Seed.EMPTY_DIRECTORY), LISTING),
                    expected = emptyList(),
                    what = "the entries",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "fails to list a missing path with not found") {
            subject.use { provider ->
                Expect.failure(provider.list(Seed.MISSING), FileFailure.NotFound, LISTING)
            }
        },
        ProviderCheck(group = GROUP, name = "fails to list a file with the wrong kind") {
            subject.use { provider ->
                val expected = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
                Expect.failure(provider.list(Seed.A), expected, LISTING)
            }
        },
        ProviderCheck(group = GROUP, name = "carries the attributes of every entry") {
            subject.use { provider ->
                val entries = Expect.success(provider.list(Seed.ONE), LISTING)
                val kinds = entries.sortedBy { entry -> entry.name }.map { entry -> entry.attributes.kind }
                Expect.equal(actual = kinds, expected = listOf(FileKind.File, FileKind.Directory), what = "the kinds")
            }
        },
    )
}
