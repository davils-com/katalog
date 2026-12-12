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

import com.davils.katalog.files.Entry
import com.davils.katalog.files.FileError

internal object Listing {
    fun names(spot: Spot): Raw<List<String>> =
        spot.directory { directory -> directory.names(spot.limits.maxListEntries) }.map { names -> names.sorted() }

    fun typed(spot: Spot, names: List<String>): Raw<List<Entry>> = spot.directory { directory ->
        val typed = ArrayList<Entry>()
        val outcome = names.fold(done) { result, name ->
            result.then {
                val found = directory.attributes(name, isFollowingLinks = false).orNullIfMissing()
                found.map { attributes -> if (attributes != null) typed.add(spot.child(name).typed(attributes)) }
            }
        }
        outcome.map { typed.toList() }
    }

    fun isEmpty(spot: Spot): Raw<Boolean> = spot.directory { directory ->
        val names = directory.names(limit = 1)
        names.map { found -> found.isEmpty() }.recover(FileError.LimitExceeded) { Raw.Ok(false) }
    }
}
