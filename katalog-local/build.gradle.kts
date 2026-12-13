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
    id("katalog.host-library")
}

kreate {
    project {
        description = "The provider of the local disk for the file system of Katalog on the JVM and Kotlin/Native: " +
            "confined below its root without a race, atomic and durable writes, locks of the operating system and " +
            "the watchers of the operating system, all through katalog-files."
    }
}

dependencies {
    commonMainApi(project(":katalog-core"))
    commonMainApi(project(":katalog-directories"))
    commonMainApi(project(":katalog-files"))
}

val testConfigurations: Set<String> = setOf(
    "commonUnitTestImplementation",
    "nativeTestImplementation",
    "commonIntegrationTestImplementation",
)

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.project(":katalog-testing"))
}
