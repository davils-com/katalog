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

package com.davils.katalog.directories.fixture

import com.davils.knot.platform.Host
import com.davils.knot.platform.hostProbe

internal object Hosts {
    val linux: Host = jvm("Linux")
    val macOs: Host = jvm("Mac OS X")
    val windows: Host = jvm("Windows 11")
    val freeBsd: Host = jvm("FreeBSD")
    val unknown: Host = jvm("Plan 9")
    val browser: Host = Host.detect(
        hostProbe {
            hasWindow = true
            userAgent = "Mozilla/5.0 (X11; Linux x86_64) Firefox/133.0"
        },
    )
    val unknownWasm: Host = Host.detect(hostProbe { })
    val node: Host = Host.detect(
        hostProbe {
            nodeVersion = "22.11.0"
            processPlatform = "linux"
            processArch = "x64"
        },
    )

    private fun jvm(osName: String): Host = Host.detect(
        hostProbe {
            isJvm = true
            this.osName = osName
            osArch = "amd64"
            javaVersion = "25.0.1"
        },
    )
}
