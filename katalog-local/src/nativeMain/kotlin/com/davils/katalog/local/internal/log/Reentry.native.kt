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

package com.davils.katalog.local.internal.log

import kotlin.native.concurrent.ThreadLocal

@ThreadLocal
private val inside: BooleanArray = BooleanArray(1)

internal actual fun enterLogging(): Boolean {
    val isFree = !inside[0]
    inside[0] = true
    return isFree
}

internal actual fun leaveLogging() {
    inside[0] = false
}
