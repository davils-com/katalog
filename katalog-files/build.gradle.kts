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
    id("katalog.kotlin-jni-library")
}

kreate {
    project {
        description = "Paths and files of the host on every target: the paths and the canonical Unicode forms of " +
            "their names everywhere, the files of the disk on the JVM and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(libs.kore.core)
    commonMainApi(libs.knot.platform)
    commonMainApi(libs.kotlinx.coroutines.core)
    commonMainApi(libs.kotlinx.io.core)
}

val nativePlatforms: List<String> = listOf(
    "linux-x86_64",
    "linux-aarch64",
    "macos-aarch64",
    "macos-x86_64",
    "windows-x86_64",
    "windows-aarch64",
)

val nativeLibraries: NamedDomainObjectProvider<Configuration> = configurations.register("nativeLibraries") {
    description = "The native library of every platform, which the consumers of katalog-files receive at runtime on " +
        "the JVM."
    isCanBeConsumed = false
    isCanBeResolved = false
}

nativePlatforms.forEach { platform ->
    val coordinates = provider { "${project.group}:${project.name}-$platform:${project.version}" }
    dependencies.addProvider(nativeLibraries.name, coordinates)
}

val publishedRuntime: String = "jvmRuntimeElements-published"

configurations.matching { configuration -> configuration.name == publishedRuntime }.configureEach {
    extendsFrom(nativeLibraries.get())
}

val testConfigurations: Set<String> = setOf("jvmAndNativeUnitTestImplementation", "nativeTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.project(":katalog-testing"))
}
