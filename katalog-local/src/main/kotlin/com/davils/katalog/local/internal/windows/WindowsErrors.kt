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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.host.HostFailure

internal object WindowsErrors {
    private val failures: Map<Long, HostFailure> = mapOf(
        1L to HostFailure.Unsupported,
        2L to HostFailure.NotFound,
        3L to HostFailure.NotFound,
        5L to HostFailure.AccessDenied,
        6L to HostFailure.Closed,
        32L to HostFailure.Busy,
        33L to HostFailure.Busy,
        39L to HostFailure.NoSpace,
        50L to HostFailure.Unsupported,
        80L to HostFailure.AlreadyExists,
        112L to HostFailure.NoSpace,
        123L to HostFailure.InvalidName,
        145L to HostFailure.NotEmpty,
        183L to HostFailure.AlreadyExists,
        267L to HostFailure.NotDirectory,
        336L to HostFailure.IsDirectory,
        681L to HostFailure.Confinement,
        995L to HostFailure.Closed,
        1295L to HostFailure.NoSpace,
        1314L to HostFailure.AccessDenied,
        1920L to HostFailure.Confinement,
        4390L to HostFailure.WrongKind,
        4395L to HostFailure.Confinement,
    )

    fun of(code: Long): HostFailure = failures[code] ?: HostFailure.Io
}
