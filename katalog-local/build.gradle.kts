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
    id("katalog.jvm-native-library")
}

kreate {
    project {
        description = "The provider of the local disk for the file system of Katalog: confined below its root without a " +
            "race, atomic and durable writes, locks of the operating system and native watchers."
    }
}

dependencies {
    api(project(":katalog-core"))
    api(project(":katalog-directories"))
}

val nativePlatforms: List<String> = listOf("macos-aarch64", "macos-x86_64", "windows-x86_64", "windows-aarch64")

val nativeLibraries: NamedDomainObjectProvider<Configuration> = configurations.register("nativeLibraries") {
    description = "The native library of every platform, which the consumers of katalog-local receive at runtime."
    isCanBeConsumed = false
    isCanBeResolved = false
}

nativePlatforms.forEach { platform ->
    val coordinates = provider { "${project.group}:${project.name}-$platform:${project.version}" }
    dependencies.addProvider(nativeLibraries.name, coordinates)
}

configurations.named("runtimeElements") { extendsFrom(nativeLibraries.get()) }

val testConfigurations: Set<String> = setOf("unitTestImplementation", "integrationTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.project(mapOf("path" to ":katalog-testing")))
}
