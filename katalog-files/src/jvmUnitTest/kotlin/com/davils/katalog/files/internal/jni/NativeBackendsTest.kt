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

import com.davils.katalog.files.FilesBackend
import com.davils.katalog.files.internal.disk.platformBackend
import com.davils.katalog.files.internal.jdk.JdkBackend
import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class NativeBackendsTest : FunSpec({
    context("the backend of this host") {
        test("runs the confined backend over the native library on Linux, macOS and Windows") {
            val backend = platformBackend()
            val isNative = Host.current.system in setOf(HostSystem.Linux, HostSystem.MacOs, HostSystem.Windows)

            FilesNative.isLoaded shouldBe true
            (backend.capabilities.backend == FilesBackend.JdkWithNative) shouldBe isNative
            backend.capabilities.isConfined shouldBe isNative
            backend.fallback shouldBe JdkBackend.takeIf { isNative }
            JdkBackend.fallback shouldBe null
        }
    }

    context("choosing a backend") {
        test("takes the native backend of the system once the library is loaded") {
            val linux = NativeBackends.of(HostSystem.Linux) { true }
            val macos = NativeBackends.of(HostSystem.MacOs) { true }

            linux.capabilities.backend shouldBe FilesBackend.JdkWithNative
            linux.capabilities.hasPosixAttributes shouldBe true
            macos.capabilities.backend shouldBe FilesBackend.JdkWithNative
            macos.capabilities.isNativeWatch shouldBe true
            NativeBackends.of(HostSystem.Windows) { true } shouldBe NativeWindowsBackend
        }

        test("falls back to the JDK backend without the library or on another system") {
            NativeBackends.of(HostSystem.Linux) { false } shouldBe JdkBackend
            NativeBackends.of(HostSystem.Windows) { false } shouldBe JdkBackend
            NativeBackends.of(HostSystem.FreeBsd) { true } shouldBe JdkBackend
            NativeBackends.of(HostSystem.Unknown) { true } shouldBe JdkBackend
        }
    }
})
