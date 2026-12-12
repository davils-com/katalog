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
    id("katalog.kotlin-library")
}

kreate {
    project {
        description = "The virtual file system of a Davils application: paths, mounts, providers, a snapshot of what " +
            "it saw, change events, access rules, limits and telemetry, with a provider in memory."
    }
}

dependencies {
    commonMainApi(libs.kore.core)
    commonMainApi(libs.kore.kheck)
    commonMainApi(libs.konfetti.core)
    commonMainApi(libs.kollect.core)
    commonMainApi(libs.kotlinx.coroutines.core)
    commonMainApi(libs.kotlinx.io.bytestring)
    commonMainApi(libs.knot.shutdown)
    commonMainApi(project(":katalog-directories"))
    commonMainImplementation(project(":katalog-files"))
    commonMainImplementation(libs.kontinuity.bulkhead)
    commonMainImplementation(libs.kontinuity.time.limiter)
}

val testConfigurations: Set<String> = setOf("commonUnitTestImplementation", "wasmJsTestImplementation", "nativeTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.project(":katalog-testing"))
    dependencies.add(project.dependencies.create(libs.konfetti.testing.get()))
}
