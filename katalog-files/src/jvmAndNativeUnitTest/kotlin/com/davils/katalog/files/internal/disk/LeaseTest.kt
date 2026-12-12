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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val HANDLE: String = "handle"

class LeaseTest : FunSpec({
    context("closing") {
        test("closes the handle once its last user is done") {
            val closed = ArrayList<String>()
            val lease = Lease(HANDLE) { handle -> closed.add(handle) }

            val outcome = lease.leased {
                lease.close()
                lease.close()
                Raw.Ok(closed.size)
            }

            outcome.valueOrNull() shouldBe 0
            closed shouldContainExactly listOf(HANDLE)
            lease.isOpen shouldBe false
        }

        test("waits for every nested user") {
            val closed = ArrayList<String>()
            val lease = Lease(HANDLE) { handle -> closed.add(handle) }

            val outcome = lease.leased {
                lease.leased {
                    lease.close()
                    done
                }
                Raw.Ok(closed.size)
            }

            outcome.valueOrNull() shouldBe 0
            closed shouldContainExactly listOf(HANDLE)
        }

        test("closes an idle handle once and refuses later users") {
            val closed = ArrayList<String>()
            val lease = Lease(HANDLE) { handle -> closed.add(handle) }

            lease.close()
            lease.close()

            closed shouldContainExactly listOf(HANDLE)
            lease.leased { done }.errorOrNull() shouldBe FileError.Closed
        }
    }
})
