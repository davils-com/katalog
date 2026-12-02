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
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.provider.PermissionProvider
import com.davils.katalog.testing.ProviderCheck

private const val GROUP: String = "permissions"
private const val PERMISSIONS: String = "the permissions"

internal class PermissionChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "stores and reports the permissions it was given") {
            subject.useAs<PermissionProvider> { provider ->
                Expect.success(provider.setPermissions(Seed.A, FilePermissions.OWNER_ONLY), "setting permissions")
                Expect.equal(
                    actual = Expect.success(provider.permissions(Seed.A), PERMISSIONS),
                    expected = FilePermissions.OWNER_ONLY,
                    what = PERMISSIONS,
                )
                val attributes = Expect.success(provider.attributes(Seed.A), "the attributes")
                Expect.equal(
                    actual = attributes.permissions,
                    expected = FilePermissions.OWNER_ONLY,
                    what = "the permissions in the attributes",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "names an owner") {
            subject.useAs<PermissionProvider> { provider ->
                Expect.isTrue(
                    Expect.success(provider.owner(Seed.A), "the owner").user.isNotBlank(),
                    "the owner has a user",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "reports not found for a missing path") {
            subject.useAs<PermissionProvider> { provider ->
                Expect.failure(provider.permissions(Seed.MISSING), FileFailure.NotFound, PERMISSIONS)
                Expect.failure(provider.owner(Seed.MISSING), FileFailure.NotFound, "the owner")
                Expect.failure(
                    provider.setPermissions(Seed.MISSING, FilePermissions.OWNER_ONLY),
                    FileFailure.NotFound,
                    PERMISSIONS,
                )
            }
        },
    )
}
