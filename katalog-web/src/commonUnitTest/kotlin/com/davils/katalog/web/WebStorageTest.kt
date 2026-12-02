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

package com.davils.katalog.web

import com.davils.katalog.web.internal.BrowserFailure
import com.davils.katalog.web.internal.StorageBackend
import com.davils.katalog.web.internal.fixture.FakeStorage
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.property.Arb
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val PREFIX: String = "inventory."
private const val OTHER: String = "billing."
private const val WIDTH: String = "window.width"
private const val THEME: String = "theme"
private const val WIDE: String = "1440"
private const val FULL_WIDTH: String = "inventory.window.width"
private const val SMALL_LIMIT: Int = 2
private const val DARK: String = "dark"
private const val LIGHT: String = "light"
private const val OWN_THEME: String = "$PREFIX$THEME"
private const val FOREIGN_THEME: String = "$OTHER$THEME"

private fun storageOn(backend: StorageBackend, block: WebStorageBuilder.() -> Unit = {}): WebStorage = webStorage {
    prefix = PREFIX
    this.backend = backend
    block()
}

private fun <T> failed(failure: WebStorageFailure): WebStorageResult<T> = WebStorageResult.Failure(failure)

class WebStorageTest : FunSpec({
    context("reading") {
        test("returns the value under the key of the prefix") {
            val storage = storageOn(FakeStorage(FULL_WIDTH to WIDE))

            storage.get(WIDTH).valueOrNull() shouldBe WIDE
        }

        test("returns null for an absent key") {
            storageOn(FakeStorage()).get(WIDTH) shouldBe WebStorageResult.Success(null)
        }

        test("does not see the same key of another prefix") {
            val storage = storageOn(FakeStorage("$OTHER$WIDTH" to WIDE))

            storage.get(WIDTH).valueOrNull() shouldBe null
        }

        test("refuses a stored value longer than the limit instead of truncating it") {
            val storage = storageOn(FakeStorage(FULL_WIDTH to WIDE)) { maxValueLength = SMALL_LIMIT }

            storage.get(WIDTH) shouldBe failed(WebStorageFailure.ValueTooLong)
        }

        test("reports what the browser refuses") {
            val backend = FakeStorage().apply { readFailure = BrowserFailure.Security }

            storageOn(backend).get(WIDTH) shouldBe failed(WebStorageFailure.Refused)
        }

        test("refuses keys outside the grammar before asking the browser") {
            val backend = FakeStorage().apply { readFailure = BrowserFailure.Security }
            val keys = listOf("", "a b", "ä", "a/b", "k".repeat(WebLimits.MAX_KEY_LENGTH + 1))

            keys.forEach { key -> storageOn(backend).get(key) shouldBe failed(WebStorageFailure.InvalidKey) }
        }

        test("accepts the longest key and every character of the grammar") {
            val storage = storageOn(FakeStorage())

            storage.get("k".repeat(WebLimits.MAX_KEY_LENGTH)) shouldBe WebStorageResult.Success(null)
            storage.get("Az09.-_$:") shouldBe WebStorageResult.Success(null)
        }
    }

    context("writing") {
        test("stores the value under the prefix") {
            val backend = FakeStorage()

            storageOn(backend).set(key = WIDTH, value = WIDE) shouldBe WebStorageResult.Success(Unit)
            backend.entries shouldBe mapOf(FULL_WIDTH to WIDE)
        }

        test("accepts a value at the limit and refuses one beyond it") {
            val storage = storageOn(FakeStorage()) { maxValueLength = SMALL_LIMIT }

            storage.set(key = WIDTH, value = "ab") shouldBe WebStorageResult.Success(Unit)
            storage.set(key = WIDTH, value = "abc") shouldBe failed(WebStorageFailure.ValueTooLong)
        }

        test("refuses an invalid key") {
            storageOn(FakeStorage()).set(key = "a b", value = WIDE) shouldBe failed(WebStorageFailure.InvalidKey)
        }

        test("refuses a new key beyond the most keys but replaces an existing one") {
            val backend = FakeStorage("${PREFIX}a" to "1", "${PREFIX}b" to "2", "${OTHER}c" to "3")
            val storage = storageOn(backend) { maxKeys = SMALL_LIMIT }

            storage.set(key = "c", value = "3") shouldBe failed(WebStorageFailure.TooManyKeys)
            storage.set(key = "a", value = "9") shouldBe WebStorageResult.Success(Unit)
            backend.entries["${PREFIX}a"] shouldBe "9"
        }

        test("maps a full quota to its own failure") {
            val backend = FakeStorage().apply { writeFailure = BrowserFailure.QuotaExceeded }

            storageOn(backend).set(key = WIDTH, value = WIDE) shouldBe failed(WebStorageFailure.QuotaExceeded)
        }

        test("reports a refused existence check") {
            val backend = FakeStorage().apply { readFailure = BrowserFailure.Unavailable }

            storageOn(backend).set(key = WIDTH, value = WIDE) shouldBe failed(WebStorageFailure.Unavailable)
        }

        test("reports an area too crowded to count the keys of a new one") {
            val backend = FakeStorage().apply { reportedLength = WebLimits.MAX_SCANNED_ENTRIES + 1 }

            storageOn(backend).set(key = WIDTH, value = WIDE) shouldBe failed(WebStorageFailure.TooManyEntries)
        }
    }

    context("removing") {
        test("removes the key and says whether it existed") {
            val backend = FakeStorage(FULL_WIDTH to WIDE)
            val storage = storageOn(backend)

            storage.remove(WIDTH) shouldBe WebStorageResult.Success(true)
            storage.remove(WIDTH) shouldBe WebStorageResult.Success(false)
            backend.entries shouldBe emptyMap()
        }

        test("refuses an invalid key") {
            storageOn(FakeStorage()).remove("") shouldBe failed(WebStorageFailure.InvalidKey)
        }

        test("reports a refused read and a refused removal") {
            val unreadable = FakeStorage(FULL_WIDTH to WIDE).apply { readFailure = BrowserFailure.Failed }
            val unremovable = FakeStorage(FULL_WIDTH to WIDE).apply { removeFailure = BrowserFailure.Security }

            storageOn(unreadable).remove(WIDTH) shouldBe failed(WebStorageFailure.Refused)
            storageOn(unremovable).remove(WIDTH) shouldBe failed(WebStorageFailure.Refused)
        }
    }

    context("listing, counting and clearing") {
        test("see only the valid keys of the prefix, sorted") {
            val backend = FakeStorage(
                FULL_WIDTH to WIDE,
                OWN_THEME to DARK,
                FOREIGN_THEME to LIGHT,
                "${PREFIX}not valid" to "x",
                PREFIX to "bare",
            )
            val storage = storageOn(backend)

            storage.keys().valueOrNull() shouldContainExactly listOf(THEME, WIDTH)
            storage.count() shouldBe WebStorageResult.Success(SMALL_LIMIT)
        }

        test("clear removes the keys of the prefix and nothing else") {
            val backend = FakeStorage(FULL_WIDTH to WIDE, OWN_THEME to DARK, FOREIGN_THEME to LIGHT)

            storageOn(backend).clear() shouldBe WebStorageResult.Success(SMALL_LIMIT)
            backend.entries shouldBe mapOf(FOREIGN_THEME to LIGHT)
        }

        test("stop at the first removal the browser refuses") {
            val backend = FakeStorage(FULL_WIDTH to WIDE).apply { removeFailure = BrowserFailure.QuotaExceeded }

            storageOn(backend).clear() shouldBe failed(WebStorageFailure.QuotaExceeded)
        }

        test("report an area that is unavailable or too crowded") {
            val crowded = FakeStorage().apply { reportedLength = WebLimits.MAX_SCANNED_ENTRIES + 1 }
            val unavailable = FakeStorage().apply { reportedLength = -1 }

            storageOn(crowded).keys() shouldBe failed(WebStorageFailure.TooManyEntries)
            storageOn(crowded).count() shouldBe failed(WebStorageFailure.TooManyEntries)
            storageOn(unavailable).clear() shouldBe failed(WebStorageFailure.Unavailable)
        }

        test("scan an area at the limit of entries") {
            val backend = FakeStorage().apply { reportedLength = WebLimits.MAX_SCANNED_ENTRIES }

            storageOn(backend).count() shouldBe WebStorageResult.Success(0)
        }
    }

    context("isolation") {
        test("keeps the entries of two prefixes apart for any key") {
            checkAll(Arb.string(maxSize = WebLimits.MAX_KEY_LENGTH)) { key ->
                val backend = FakeStorage()
                val own = storageOn(backend)
                val other = storageOn(backend) { prefix = OTHER }

                own.set(key = key, value = WIDE)
                other.get(key).valueOrNull() shouldBe null
                other.count() shouldBe WebStorageResult.Success(0)
                other.clear()
                backend.entries.keys.forEach { stored -> stored shouldNotContain OTHER }
            }
        }
    }

    context("the storage") {
        test("shows its area and prefix") {
            val storage = storageOn(FakeStorage())

            storage.toString() shouldBe "WebStorage(area=Local, prefix=$PREFIX)"
            storage.configuration.area shouldBe WebStorageArea.Local
            storage.isAvailable shouldBe true
        }

        test("is unavailable on the hosts of the tests, the JVM and Node.js") {
            val storage = webStorage(WebStorageArea.Session) { prefix = PREFIX }

            storage.isAvailable shouldBe false
            storage.get(WIDTH) shouldBe failed(WebStorageFailure.Unavailable)
            storage.set(key = WIDTH, value = WIDE) shouldBe failed(WebStorageFailure.Unavailable)
            storage.remove(WIDTH) shouldBe failed(WebStorageFailure.Unavailable)
            storage.keys() shouldBe failed(WebStorageFailure.Unavailable)
        }
    }
})
