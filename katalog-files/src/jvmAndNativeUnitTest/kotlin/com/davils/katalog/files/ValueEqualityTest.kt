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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.EPOCH_TIMES
import com.davils.katalog.files.internal.disk.attributesOf
import com.davils.kore.core.size.bytes
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val TEXT: String = "text"
private const val TOTAL: Long = 3
private const val USABLE: Long = 2
private const val FREE: Long = 1
private const val NAME: String = "b.txt"

private fun storeNamed(name: String): FileStore = FileStore(
    name = name,
    type = TEXT,
    isReadOnly = false,
    totalSpace = TOTAL,
    usableSpace = USABLE,
    unallocatedSpace = FREE,
)

private fun capabilities(isConfined: Boolean, isAccessConfined: Boolean = true): FilesCapabilities = FilesCapabilities(
    backend = FilesBackend.Jdk,
    isAccessConfined = isAccessConfined,
    isConfined = isConfined,
    hasPosixAttributes = true,
    hasDosAttributes = false,
    isNativeWatch = true,
)

class ValueEqualityTest : FunSpec({
    context("a file store") {
        test("equals only a store with the same values") {
            storeNamed(TEXT) shouldBe storeNamed(TEXT)
            storeNamed(TEXT).hashCode() shouldBe storeNamed(TEXT).hashCode()
            storeNamed(TEXT) shouldNotBe storeNamed(TEXT + TEXT)
            storeNamed(TEXT).equals(TEXT) shouldBe false
        }

        test("is described by a store of sizes") {
            val store = Store(storeNamed(TEXT))

            store.name shouldBe TEXT
            store.type shouldBe TEXT
            store.total shouldBe TOTAL.bytes
            store.usable shouldBe USABLE.bytes
            store.free shouldBe FREE.bytes
            store.isReadOnly shouldBe false
            store shouldBe Store(storeNamed(TEXT))
            store shouldNotBe Store(storeNamed(TEXT + TEXT))
            store.equals(TEXT) shouldBe false
            store.toString() shouldContain "total=3 B"
        }
    }

    context("a file key") {
        test("equals only a key of the same text") {
            FileKey(TEXT) shouldBe FileKey(TEXT)
            FileKey(TEXT).equals(TEXT) shouldBe false
        }
    }

    context("the capabilities") {
        test("equal only capabilities with the same values") {
            capabilities(isConfined = true) shouldBe capabilities(isConfined = true)
            capabilities(isConfined = true).hashCode() shouldBe capabilities(isConfined = true).hashCode()
            capabilities(isConfined = true) shouldNotBe capabilities(isConfined = false)
            capabilities(isConfined = false) shouldNotBe capabilities(isConfined = false, isAccessConfined = false)
            capabilities(isConfined = false, isAccessConfined = false).toString() shouldContain "isAccessConfined=false"
            capabilities(isConfined = true).equals(TEXT) shouldBe false
        }
    }

    context("a configuration") {
        test("equals only a configuration") {
            val configuration = Disk(EmptyCoroutineContext).configuration

            configuration shouldBe disk().configuration
            configuration.equals(TEXT) shouldBe false
            configuration.limits.equals(TEXT) shouldBe false
            configuration.locks.equals(TEXT) shouldBe false
            val slower = DiskBuilder(EmptyCoroutineContext)
            slower.locks { pollInterval = 1.seconds }
            val patient = DiskBuilder(EmptyCoroutineContext)
            patient.locks { timeout = 1.minutes }
            configuration.locks shouldNotBe slower.build().locks
            configuration.locks shouldNotBe patient.build().locks
            attempt { null }.hashCode() shouldBe 0
            FileInfo(attributesOf()).toString() shouldContain "owner=none"
        }
    }

    context("what is known about an entry") {
        test("names the type and keeps every value") {
            val attributes = FileAttributes(
                type = FileType.SymbolicLink,
                size = 1,
                times = EPOCH_TIMES,
                key = FileKey(TEXT),
                permissions = setOf(PosixPermission.OwnerRead),
                owner = TEXT,
                group = TEXT,
                dosAttributes = setOf(DosAttribute.Hidden),
                linkCount = 1,
            )
            val info = FileInfo(attributes)

            info.isLink shouldBe true
            info.isFile shouldBe false
            info.isOther shouldBe false
            info.isDirectory shouldBe false
            info.size shouldBe 1.bytes
            info.created shouldBe null
            info.lastAccess shouldBe EPOCH_TIMES.lastAccess
            info.owner shouldBe TEXT
            info.group shouldBe TEXT
            info.permissions shouldBe permissions("r--------")
            info.dosAttributes shouldBe setOf(DosAttribute.Hidden)
            info.key shouldBe FileKey(TEXT)
            info.linkCount shouldBe 1L
            FileInfo(attributesOf(type = FileType.Other)).isOther shouldBe true
            FileInfo(attributesOf()).permissions shouldBe null
            info shouldBe FileInfo(attributes)
            info.hashCode() shouldBe FileInfo(attributes).hashCode()
            info shouldNotBe FileInfo(attributesOf())
            info.equals(TEXT) shouldBe false
            info.toString() shouldContain "type=SymbolicLink"
        }

        test("tells what may be done with it") {
            val access = Access(isReadable = true, isWritable = false, isExecutable = true)

            access shouldBe Access(isReadable = true, isWritable = false, isExecutable = true)
            access.hashCode() shouldBe Access(isReadable = true, isWritable = false, isExecutable = true).hashCode()
            access shouldNotBe Access(isReadable = true, isWritable = true, isExecutable = true)
            access.equals(TEXT) shouldBe false
            access shouldNotBe Access(isReadable = false, isWritable = false, isExecutable = true)
            access shouldNotBe Access(isReadable = true, isWritable = false, isExecutable = false)
            access.toString() shouldBe "Access(isReadable=true, isWritable=false, isExecutable=true)"
        }
    }

    context("an entry of a walk") {
        test("equals only an entry with the same values") {
            val file = disk().file(TEXT)
            val relative = FilePath.parse(TEXT)
            val info = FileInfo(attributesOf())
            val entry = WalkEntry(entry = file, relativePath = relative, depth = 0, info = info)

            entry shouldBe WalkEntry(entry = file, relativePath = relative, depth = 0, info = info)
            val same = WalkEntry(entry = file, relativePath = relative, depth = 0, info = info)
            entry.hashCode() shouldBe same.hashCode()
            entry shouldNotBe WalkEntry(entry = file, relativePath = relative, depth = 1, info = info)
            entry shouldNotBe WalkEntry(entry = disk().file(NAME), relativePath = relative, depth = 0, info = info)
            val other = FileInfo(attributesOf(type = FileType.Directory))
            entry shouldNotBe WalkEntry(entry = file, relativePath = relative, depth = 0, info = other)
            entry.equals(TEXT) shouldBe false
            entry.toString() shouldContain "depth=0"
            entry.path shouldBe file.path
        }
    }

    context("the handles") {
        test("equal only a handle of the same kind, disk and path") {
            val disk = disk()

            disk.file(TEXT) shouldBe disk.file(TEXT)
            disk.file(TEXT).hashCode() shouldBe disk.file(TEXT).hashCode()
            disk.file(TEXT) shouldNotBe disk.directory(TEXT)
            disk.file(TEXT) shouldNotBe disk().file(TEXT)
            disk.directory(TEXT) shouldBe disk.directory(TEXT)
            disk.link(TEXT) shouldBe disk.link(TEXT)
            disk.link(TEXT) shouldNotBe disk.file(TEXT)
            disk.entry(TEXT) shouldBe disk.entry(TEXT)
            disk.entry(TEXT).hashCode() shouldBe disk.entry(TEXT).hashCode()
            disk.entry(TEXT).equals(TEXT) shouldBe false
            disk.directory(TEXT).equals(TEXT) shouldBe false
            disk.directory(TEXT) shouldNotBe disk.directory(NAME)
            disk.file(TEXT).toString() shouldBe "DiskFile(\"$TEXT\")"
            disk.directory(TEXT).toString() shouldBe "DiskDirectory(\"$TEXT\")"
            disk.link(TEXT).toString() shouldBe "DiskLink(\"$TEXT\")"
            disk.entry(TEXT).toString() shouldBe "DiskEntry(\"$TEXT\")"
        }

        test("name their parent and their name") {
            val disk = disk()
            val file = disk.file("a/$NAME")

            file.name shouldBe NAME
            file.parent shouldBe disk.directory("a")
            disk.directory("a").parent shouldBe null
            file.disk shouldBe disk
            (disk.directory("a") / NAME).path shouldBe file.path
            disk.directory("a").file(NAME) shouldBe file
            disk.directory("a").entry(NAME) shouldBe disk.entry(file.path)
            disk.directory("a").link(NAME) shouldBe disk.link(file.path)
            disk.directory("a").directory("b") shouldBe disk.directory("a/b")
        }
    }
})
