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

#pragma once

#include "katalog/filesystem/local/darwin/EventQueue.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog/native/HandleTable.h"

#include <CoreServices/CoreServices.h>
#include <dispatch/dispatch.h>
#include <jni.h>
#include <string>

namespace katalog::filesystem::local::darwin {

class EventStream final {
public:
    explicit EventStream(std::size_t queueBytes) noexcept;
    ~EventStream();
    EventStream(const EventStream&) = delete;
    EventStream& operator=(const EventStream&) = delete;
    EventStream(EventStream&&) = delete;
    EventStream& operator=(EventStream&&) = delete;

    [[nodiscard]] jlong read(const native::DirectBuffer& target, jint length, jint timeoutMillis) noexcept;
    void cancel() noexcept;

    [[nodiscard]] static jlong open(const std::string& path, jint latencyMillis, jint queueBytes) noexcept;
    [[nodiscard]] static native::HandleTable<EventStream>& table() noexcept;

private:
    [[nodiscard]] bool start(const std::string& path, jint latencyMillis) noexcept;
    static void onEvents(ConstFSEventStreamRef source, void* info, size_t count, void* paths,
                         const FSEventStreamEventFlags* flags, const FSEventStreamEventId* ids) noexcept;
    static void drained(void* context) noexcept;

    EventQueue queue;
    dispatch_queue_t dispatch = nullptr;
    FSEventStreamRef stream = nullptr;
    bool started = false;
};

}
