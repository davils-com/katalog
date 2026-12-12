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

package com.davils.katalog.files.internal.windows

internal interface NtInformationApi {
    fun stat(handle: Long, target: ByteArray): Long

    fun identify(handle: Long, target: ByteArray): Long

    fun readDirectory(handle: Long, target: ByteArray, isRestarting: Boolean): Long

    fun rename(handle: Long, targetParent: Long, name: String, isReplacing: Boolean): Long

    fun link(handle: Long, targetParent: Long, name: String): Long

    fun dispose(handle: Long): Long

    fun readReparse(handle: Long, target: ByteArray): Long

    fun writeReparse(handle: Long, source: ByteArray, length: Int): Long

    fun setBasic(handle: Long, times: NtTimes, attributes: Int): Long

    fun ownerSid(handle: Long, target: ByteArray): Long
}
