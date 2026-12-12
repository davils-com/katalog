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

@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
module com.davils.katalog.core {
    requires transitive kotlin.stdlib;
    requires transitive com.davils.kore.core;
    requires transitive com.davils.kore.kheck;
    requires transitive com.davils.konfetti.core;
    requires transitive com.davils.kollect.core;
    requires transitive kotlinx.coroutines.core;
    requires transitive kotlinx.io.bytestring;
    requires transitive com.davils.knot.shutdown;
    requires transitive com.davils.katalog.directories;
    requires com.davils.katalog.files;
    requires com.davils.kontinuity.bulkhead;
    requires com.davils.kontinuity.timelimiter;

    exports com.davils.katalog.core;
    exports com.davils.katalog.core.access;
    exports com.davils.katalog.core.append;
    exports com.davils.katalog.core.event;
    exports com.davils.katalog.core.file;
    exports com.davils.katalog.core.ignore;
    exports com.davils.katalog.core.limit;
    exports com.davils.katalog.core.log;
    exports com.davils.katalog.core.memory;
    exports com.davils.katalog.core.mount;
    exports com.davils.katalog.core.path;
    exports com.davils.katalog.core.provider;
}
