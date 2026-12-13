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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.internal.disk.Raw
import com.davils.knot.platform.HostSystem

private const val MAX_RETRIES: Int = 64

internal class PosixPlatform(val errnos: Errnos, system: HostSystem) {
    private val refusedFlags: Set<Int> = setOf(errnos.invalid, errnos.noCall)

    val renameRefusals: Set<Int> = refusedFlags.takeIf { system == HostSystem.Linux }.orEmpty()

    val isFullSync: Boolean = system == HostSystem.MacOs

    val isInotify: Boolean = system == HostSystem.Linux

    val isFsEvents: Boolean = system == HostSystem.MacOs

    fun retried(call: () -> Long): Long {
        val interrupted = -errnos.interrupted.toLong()
        var attempt = 0
        var result = call()
        while (result == interrupted && attempt < MAX_RETRIES) {
            attempt++
            result = call()
        }
        return result
    }

    fun failed(result: Long): Raw.Failed = errnos.failed(codeOf(result))

    fun codeOf(result: Long): Int = (-result.coerceIn(minimumValue = -Int.MAX_VALUE.toLong(), maximumValue = 0)).toInt()

    fun <T> checked(call: () -> Long, value: (Long) -> T): Raw<T> {
        val result = retried(call)
        if (result < 0) return failed(result)
        return Raw.Ok(value(result))
    }

    fun unit(call: () -> Long): Raw<Unit> = checked(call) { }

    fun handle(call: () -> Long): Raw<Int> = checked(call) { value -> value.toInt() }

    companion object {
        fun of(system: HostSystem): PosixPlatform? = when (system) {
            HostSystem.Linux -> PosixPlatform(LinuxErrnos.errnos, system)

            HostSystem.MacOs -> PosixPlatform(MacosErrnos.errnos, system)

            HostSystem.Windows, HostSystem.Android, HostSystem.Ios, HostSystem.ChromeOs, HostSystem.FreeBsd,
            HostSystem.Unknown,
            -> null
        }
    }
}
