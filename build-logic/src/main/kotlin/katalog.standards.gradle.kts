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

import java.time.Duration

plugins {
    id("katalog.base")
}

kreate {
    assurance {
        standards {
            enabled = true
            reviewEvery = Duration.ofDays(365)

            inventory {
                includes.set(setOf("*.md", "katalog-*/src/**", "katalog-*/jni/**"))
            }

            whatwg("html") {
                note = "WebStorage of katalog-web keeps keys of its prefix in localStorage or sessionStorage and " +
                    "follows other tabs through the storage event."
            }
            whatwg("fs") {
                note = "The provider of katalog-web keeps files in the origin private file system and writes " +
                    "a whole file through a writable stream that replaces its content only when it is closed."
            }
            rfc(1951) {
                note = "katalog-archive inflates the deflated entries of ZIP archives with an own inflater " +
                    "of stored, fixed and dynamic Huffman blocks, bounded by the limits of the archive."
            }
            rfc(8089) {
                note = "Path of katalog-core writes local files as file: paths of RFC 8089, with drive " +
                    "letters as file:///C:/ and shares of Windows as file:////server/share/."
            }
            unicode {
                note = "The file system compares names in normalization form C where a mount ignores case, and " +
                    "refuses unpaired surrogates, control, bidi and zero-width characters in names of paths and " +
                    "archives."
            }
        }
    }
}
