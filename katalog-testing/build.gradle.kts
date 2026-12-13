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
        description = "Test support for the file system of Katalog: the contract every provider passes, a fake of the " +
            "watch capability, the contract of the disk of katalog-files, a writer of valid and hostile ZIP archives " +
            "and seeds of test data."
    }
}

dependencies {
    commonMainApi(project(":katalog-core"))
    commonMainApi(project(":katalog-archive"))
    commonMainApi(project(":katalog-files"))
    commonMainApi(libs.kore.testing)
}
