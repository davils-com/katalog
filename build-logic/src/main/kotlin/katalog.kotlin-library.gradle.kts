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

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("katalog.base")
    id("katalog.dependency-locking")
    id("katalog.git-hooks")
    id("katalog.trivy")
    id("katalog.assurance")
    id("katalog.platform")
    id("katalog.web-platform")
    id("katalog.web-tools")
    id("katalog.testing")
    id("katalog.detekt")
    id("katalog.coverage")
    id("katalog.api-validation")
    id("katalog.docs")
    id("katalog.publish")
    id("katalog.archives")
    id("katalog.tool-classpaths")
}

kreate {
    assurance {
        advisories {
            configurations = setOf(
                "jvmCompileClasspath",
                "jvmRuntimeClasspath",
                "jvmUnitTestCompileClasspath",
                "jvmUnitTestRuntimeClasspath",
                "wasmJsCompileClasspath",
                "wasmJsRuntimeClasspath",
                "wasmJsTestCompileClasspath",
                "wasmJsTestRuntimeClasspath",
                "linuxX64CompileKlibraries",
                "linuxX64TestCompileKlibraries",
                "macosArm64CompileKlibraries",
                "macosArm64TestCompileKlibraries",
                "mingwX64CompileKlibraries",
                "mingwX64TestCompileKlibraries",
            )
        }
    }
}
