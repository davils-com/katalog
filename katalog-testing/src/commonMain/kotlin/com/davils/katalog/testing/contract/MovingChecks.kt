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
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.MovableProvider
import com.davils.katalog.testing.ProviderCheck

private const val GROUP: String = "moving"
private const val MOVING: String = "the move"
private val MOVED: RelativePath = RelativePath.parse("moved.md")
private val MOVED_TREE: RelativePath = RelativePath.parse("elsewhere/one")

internal class MovingChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "moves a file and leaves nothing behind") {
            subject.useAs<MovableProvider> { provider ->
                Expect.success(provider.move(source = Seed.A, target = MOVED, isOverwriting = false), MOVING)
                Expect.failure(provider.attributes(Seed.A), FileFailure.NotFound, "the source")
                Expect.equal(
                    actual = subject.bytesOf(provider, MOVED),
                    expected = Seed.HELLO_BYTES,
                    what = "the moved content",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "refuses to move onto an existing target unless overwriting") {
            subject.useAs<MovableProvider> { provider ->
                Expect.failure(
                    provider.move(source = Seed.A, target = Seed.ONE_A, isOverwriting = false),
                    FileFailure.AlreadyExists,
                    MOVING,
                )
                Expect.success(provider.move(source = Seed.A, target = Seed.ONE_A, isOverwriting = true), MOVING)
                Expect.equal(
                    actual = subject.bytesOf(provider, Seed.ONE_A),
                    expected = Seed.HELLO_BYTES,
                    what = "the overwritten content",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "moves a directory tree") {
            subject.useAs<MovableProvider> { provider ->
                Expect.success(provider.move(source = Seed.ONE, target = MOVED_TREE, isOverwriting = false), MOVING)
                Expect.equal(
                    actual = subject.bytesOf(provider, MOVED_TREE.resolve("two/b.md")).size,
                    expected = 1,
                    what = "the moved leaf",
                )
                Expect.failure(provider.attributes(Seed.TWO_B), FileFailure.NotFound, "the old leaf")
            }
        },
        ProviderCheck(group = GROUP, name = "refuses to move a directory into itself") {
            subject.useAs<MovableProvider> { provider ->
                val refused = provider.move(source = Seed.ONE, target = Seed.ONE.child("inside"), isOverwriting = false)
                Expect.failure(refused, FileFailure.TargetInsideSource, MOVING)
            }
        },
        ProviderCheck(group = GROUP, name = "reports not found for a missing source") {
            subject.useAs<MovableProvider> { provider ->
                Expect.failure(
                    provider.move(source = Seed.MISSING, target = MOVED, isOverwriting = false),
                    FileFailure.NotFound,
                    MOVING,
                )
            }
        },
    )
}
