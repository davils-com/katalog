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
    id("katalog.base")
}

val loaderPackage: String = "$group.$name.jni".lowercase().replace("-", "")

kreate {
    platform {
        jvm {
            jni {
                enabled = true
                buildType = "Release"
                generator = "Ninja"

                packaging {
                    enabled = true
                    generateLoader = true
                    digestManifest = true

                    publishing {
                        enabled = true
                        platforms = listOf(
                            "linux-x86_64",
                            "linux-aarch64",
                            "macos-aarch64",
                            "macos-x86_64",
                            "windows-x86_64",
                            "windows-aarch64",
                        )
                    }
                }
            }
        }
    }

    project {
        coverage {
            filters {
                excludes {
                    packages.add(loaderPackage)
                }
            }
        }

        apiValidation {
            ignoredPackages.add(loaderPackage)
        }
    }
}
