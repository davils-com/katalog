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
import com.davils.katalog.core.provider.LinkProvider
import com.davils.katalog.testing.ProviderCheck

private const val GROUP: String = "links"
private const val LINKING: String = "creating a link"
private const val TARGET: String = "a.md"
private val LINK: RelativePath = RelativePath.parse("link.md")

internal class LinkChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "reports a link as a link with its target") {
            subject.useAs<LinkProvider> { provider ->
                val attributes = Expect.success(provider.createSymbolicLink(LINK, TARGET), LINKING)
                Expect.equal(actual = attributes.kind, expected = FileKind.SymbolicLink, what = "the kind")
                Expect.equal(actual = attributes.linkTarget, expected = TARGET, what = "the target in the attributes")
                Expect.equal(
                    actual = Expect.success(provider.readLink(LINK), "reading the link"),
                    expected = TARGET,
                    what = "the target",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "refuses a link where something already is") {
            subject.useAs<LinkProvider> { provider ->
                Expect.failure(provider.createSymbolicLink(Seed.A, TARGET), FileFailure.AlreadyExists, LINKING)
            }
        },
        ProviderCheck(group = GROUP, name = "refuses to read a file as a link") {
            subject.useAs<LinkProvider> { provider ->
                val expected = FileFailure.WrongKind(expected = FileKind.SymbolicLink, actual = FileKind.File)
                Expect.failure(provider.readLink(Seed.A), expected, "reading a file as a link")
                Expect.failure(provider.readLink(Seed.MISSING), FileFailure.NotFound, "reading a missing link")
            }
        },
    )
}
