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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FilePermission
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.watch.WatchHint
import com.davils.katalog.local.internal.watch.WatchKind
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val SIZE: Long = 7
private const val TARGET: String = "elsewhere"

private fun nodeOf(kind: NodeKind, permissions: Set<HostPermission> = HostPermission.file(isOwnerOnly = true)) =
    NodeAttributes(kind = kind, size = SIZE, modifiedMillis = 0, permissions = permissions, identity = null)

class ProviderConversionsTest : FunSpec({
    context("attributes") {
        test("carry the size of a file only, hide dotted names and mark what the owner cannot write") {
            val file = ProviderConversions.attributesOf(nodeOf(NodeKind.File), name = ".hidden", linkTarget = null)
            val link = ProviderConversions.attributesOf(
                node = nodeOf(NodeKind.SymbolicLink, emptySet()),
                name = "link",
                linkTarget = TARGET,
            )
            val root = ProviderConversions.attributesOf(nodeOf(NodeKind.Directory), name = null, linkTarget = null)

            file.size shouldBe SIZE
            file.isHidden shouldBe true
            file.isReadOnly shouldBe false
            link.kind shouldBe FileKind.SymbolicLink
            link.size shouldBe 0L
            link.isHidden shouldBe false
            link.isReadOnly shouldBe true
            link.linkTarget shouldBe TARGET
            root.isHidden shouldBe false
            ProviderConversions.kindOf(NodeKind.Other) shouldBe FileKind.Other
        }
    }

    context("permissions") {
        test("map both ways and lose every write bit when read only") {
            val granted = setOf(HostPermission.OwnerRead, HostPermission.OwnerWrite, HostPermission.GroupWrite)
            val permissions = ProviderConversions.permissionsOf(granted)
            val readOnly = FilePermissions.of(
                listOf(FilePermission.OwnerRead, FilePermission.OwnerWrite, FilePermission.ReadOnly),
            )

            ProviderConversions.hostPermissionsOf(permissions) shouldBe granted
            ProviderConversions.hostPermissionsOf(readOnly) shouldBe setOf(HostPermission.OwnerRead)
        }
    }

    context("a hint of the watcher") {
        test("touches the path, resyncs an overflow below it and the whole root when it is lost") {
            val names = listOf("docs", "a.md")
            val path = RelativePath.parse("docs/a.md")
            val touching = WatchKind.entries - setOf(WatchKind.Overflow, WatchKind.RootChanged)

            touching.forEach { kind ->
                ProviderConversions.hintOf(WatchHint(kind, names)) shouldBe ProviderHint.Touched(path)
            }
            ProviderConversions.hintOf(WatchHint(WatchKind.Overflow, names)) shouldBe
                ProviderHint.Resync(path, isRecursive = true)
            ProviderConversions.hintOf(WatchHint(WatchKind.RootChanged, names)) shouldBe
                ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true)
            ProviderConversions.hintOf(WatchHint(WatchKind.Created, listOf(".."))) shouldBe
                ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true)
        }
    }
})
