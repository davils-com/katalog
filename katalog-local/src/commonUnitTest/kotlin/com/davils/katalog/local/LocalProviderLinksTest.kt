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

package com.davils.katalog.local

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.ensureExists
import com.davils.katalog.files.infoOrNull
import com.davils.katalog.files.permissions
import com.davils.katalog.files.setPermissions
import com.davils.katalog.files.write
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.linked
import com.davils.katalog.local.fixture.scratch
import com.davils.katalog.local.fixture.text
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.internal.disk.ProviderFailures
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val INSIDE: String = "inside"
private const val SECRET: String = "secret"
private const val NONE: Int = 0
private const val OWNER_ALL: Int = 0x1C0
private const val RELATIVE: String = "relative"
private const val ABSOLUTE: String = "absolute"
private const val ALIAS: String = "alias"
private const val ALIAS_FILE: String = "alias/file"
private const val DIR_FILE: String = "dir/file"
private const val ESCAPE: String = "escape"
private const val AWAY_FILE: String = "away/file"
private const val FIRST: String = "first"

private suspend fun linkedTree(block: suspend (root: DiskDirectory, outside: DiskDirectory) -> Unit) {
    scratch { base ->
        val root = base.directory("root")
        val outside = base.directory("outside")
        root.directory("dir").ensureExists()
        outside.ensureExists()
        root.file(DIR_FILE).write(INSIDE)
        outside.file("file").write(SECRET)
        block(root, outside)
    }
}

private suspend fun withProvider(
    root: DiskDirectory,
    policy: SymbolicLinkPolicy = SymbolicLinkPolicy.FollowInsideRoot,
    block: suspend (LocalProvider) -> Unit,
) {
    val provider = Platforms.provider(root) { symbolicLinks = policy }
    try {
        block(provider)
    } finally {
        withContext(NonCancellable) { provider.close() }
    }
}

class LocalProviderLinksTest : FunSpec({
    context("a link inside the root") {
        test("is followed when it is relative, absolute or in the middle of a path") {
            linkedTree { root, _ ->
                root.linked(name = RELATIVE, target = DIR_FILE)
                root.linked(name = ABSOLUTE, target = "${root.path}/dir/file")
                root.linked(name = ALIAS, target = "dir")
                root.directory("dir").linked(name = "up", target = "../dir/file")
                root.linked(name = "chain", target = RELATIVE)

                withProvider(root) { provider ->
                    provider.text(RELATIVE).valueOf() shouldBe INSIDE
                    provider.text(ABSOLUTE).valueOf() shouldBe INSIDE
                    provider.text(ALIAS_FILE).valueOf() shouldBe INSIDE
                    provider.text("dir/up").valueOf() shouldBe INSIDE
                    provider.text("chain").valueOf() shouldBe INSIDE
                    val listed = provider.list(RelativePath.parse(ALIAS)).valueOf()
                    listed.map { entry -> entry.name } shouldBe listOf("file", "up")
                }
            }
        }

        test("reports the target of a dangling link as missing and a loop as too many links") {
            linkedTree { root, _ ->
                root.linked(name = "dangling", target = "missing")
                root.linked(name = FIRST, target = "second")
                root.linked(name = "second", target = FIRST)

                withProvider(root) { provider ->
                    provider.text("dangling").failureOf() shouldBe FileFailure.NotFound
                    provider.text(FIRST).failureOf() shouldBe ProviderFailures.loop
                }
            }
        }

        test("is refused at the end of a path and on the way when links are not followed") {
            linkedTree { root, _ ->
                root.linked(name = RELATIVE, target = DIR_FILE)
                root.linked(name = ALIAS, target = "dir")

                withProvider(root, SymbolicLinkPolicy.DoNotFollow) { provider ->
                    provider.text(RELATIVE).failureOf() shouldBe
                        FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.SymbolicLink)
                    provider.text(ALIAS_FILE).failureOf() shouldBe FileFailure.ConfinementBreach
                    provider.list(RelativePath.parse(ALIAS)).failureOf() shouldBe
                        FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.SymbolicLink)
                    provider.readLink(RelativePath.parse(ALIAS)).valueOf() shouldBe "dir"
                }
            }
        }
    }

    context("a linked directory on the way") {
        test("is followed to describe and delete the entry behind it") {
            linkedTree { root, _ ->
                root.linked(name = ALIAS, target = "dir")

                withProvider(root) { provider ->
                    val found = provider.attributes(RelativePath.parse(ALIAS_FILE)).valueOf()
                    provider.delete(RelativePath.parse(ALIAS_FILE)).valueOf()

                    found.kind shouldBe FileKind.File
                    found.size shouldBe INSIDE.length.toLong()
                    root.file(DIR_FILE).infoOrNull() shouldBe null
                }
            }
        }
    }

    context("a link that leaves the root") {
        test("is a breach of the confinement unless the provider follows every link") {
            linkedTree { root, outside ->
                root.linked(name = ESCAPE, target = "../outside/file")
                root.linked(name = ABSOLUTE, target = "${outside.path}/file")
                root.linked(name = "away", target = outside.path.toString())

                withProvider(root) { provider ->
                    provider.text(ESCAPE).failureOf() shouldBe FileFailure.ConfinementBreach
                    provider.text(ABSOLUTE).failureOf() shouldBe FileFailure.ConfinementBreach
                    provider.text(AWAY_FILE).failureOf() shouldBe FileFailure.ConfinementBreach
                }
                withProvider(root, SymbolicLinkPolicy.Follow) { provider ->
                    provider.text(ESCAPE).valueOf() shouldBe SECRET
                    provider.text(ABSOLUTE).valueOf() shouldBe SECRET
                    provider.text(AWAY_FILE).valueOf() shouldBe SECRET
                }
            }
        }

        test("is a breach of the confinement when it points at the root of the disk or the root itself") {
            linkedTree { root, _ ->
                val disk = root.path.rootPath ?: root.path
                root.link("disk").create(disk)
                root.linked(name = "self", target = ".")

                withProvider(root, SymbolicLinkPolicy.Follow) { provider ->
                    provider.list(RelativePath.parse("disk")).failureOf() shouldBe FileFailure.ConfinementBreach
                }
                withProvider(root) { provider ->
                    provider.list(RelativePath.parse("self")).failureOf() shouldBe FileFailure.ConfinementBreach
                }
            }
        }
    }

    context("a name") {
        test("that the host refuses is unsupported") {
            linkedTree { root, _ ->
                withProvider(root) { provider ->
                    val staging = provider.attributes(RelativePath.parse(".katalog-staging.abc.part"))

                    staging.failureOf() shouldBe FileFailure.Unsupported(FileOperation.Read)
                }
            }
        }

        test("below a directory the operating system denies is unavailable").config(enabledIf = { isPosix }) {
            linkedTree { root, _ ->
                root.linked(name = ALIAS, target = "dir")
                val dir = root.directory("dir")
                dir.setPermissions(permissions(NONE))

                withProvider(root) { provider ->
                    val denied = provider.attributes(RelativePath.parse("dir/deeper/file")).failureOf()
                    val throughLink = provider.attributes(RelativePath.parse(ALIAS_FILE)).failureOf()

                    dir.setPermissions(permissions(OWNER_ALL))
                    denied shouldBe FileFailure.Unavailable(ProviderFailures.DENIED)
                    throughLink shouldBe FileFailure.Unavailable(ProviderFailures.DENIED)
                }
            }
        }
    }

    context("a root replaced after the provider opened it") {
        test("is a breach of the confinement when another directory takes its place") {
            linkedTree { root, outside ->
                withProvider(root) { provider ->
                    provider.text(DIR_FILE).valueOf() shouldBe INSIDE
                    root.renameTo("moved")
                    val replacement = outside.renameTo("root")
                    replacement.directory("dir").ensureExists()
                    replacement.file(DIR_FILE).write(SECRET)

                    provider.text(DIR_FILE).failureOf() shouldBe FileFailure.ConfinementBreach
                }
            }
        }

        test("is a breach of the confinement when a link takes its place").config(enabled = isPosix) {
            linkedTree { root, outside ->
                withProvider(root) { provider ->
                    provider.text(DIR_FILE).valueOf() shouldBe INSIDE
                    val moved = root.renameTo("moved")
                    moved.file(DIR_FILE).write(INSIDE)
                    outside.directory("dir").ensureExists()
                    outside.file(DIR_FILE).write(SECRET)
                    root.parent?.linked(name = "root", target = outside.path.toString())

                    provider.text(DIR_FILE).failureOf() shouldBe FileFailure.ConfinementBreach
                }
            }
        }
    }
})
